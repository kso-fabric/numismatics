package cz.kso.fabric.numismatics.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import cz.kso.fabric.common.exceptions.ChecksumMismatchException;
import cz.kso.fabric.common.exceptions.ServiceUnavailableException;
import cz.kso.fabric.numismatics.api.model.CoinDTO;
import cz.kso.fabric.numismatics.api.model.ManifestDTO;
import cz.kso.fabric.numismatics.api.model.ManifestFileDTO;
import cz.kso.fabric.numismatics.api.model.RulerDTO;
import cz.kso.fabric.numismatics.config.NumismaticsProperties;
import cz.kso.fabric.numismatics.mappers.CoinMapper;
import cz.kso.fabric.numismatics.mappers.CsvMapper;
import cz.kso.fabric.numismatics.mappers.PeriodMapper;
import cz.kso.fabric.numismatics.mappers.RulerMapper;
import cz.kso.fabric.numismatics.repositories.CoinRepository;
import cz.kso.fabric.numismatics.repositories.PeriodRepository;
import cz.kso.fabric.numismatics.repositories.RulerRepository;
import cz.kso.fabric.numismatics.services.filters.CoinFilter;
import cz.kso.fabric.numismatics.services.filters.CoinSpecification;
import cz.kso.fabric.numismatics.utils.MapperUtils;
import cz.kso.fabric.serviceinfo.ServiceInfoService;
import cz.kso.fabric.storage.client.DirectoryApi;
import cz.kso.fabric.storage.client.FileApi;
import cz.kso.fabric.storage.client.model.ItemDTO;
import cz.kso.fabric.storage.client.model.ItemListDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;

import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExportService {

    private final CoinRepository coinRepository;
    private final PeriodRepository periodRepository;
    private final RulerRepository rulerRepository;
    private final NumismaticsProperties properties;
    private final FileApi fileApi;
    private final DirectoryApi directoryApi;
    private final ServiceInfoService serviceInfoService;

    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public String exportCoinsCsv(CoinFilter filter) {
        log.info("Exporting coins to CSV => {}", filter);

        // TODO authorization

        var coins = coinRepository.findAll(CoinSpecification.sorted(filter));

        var format = CSVFormat.DEFAULT.builder()
                .setHeader(CsvMapper.headers())
                .setDelimiter(',')
                .setRecordSeparator("\r\n")
                .get();

        var writer = new StringWriter();

        // UTF-8 BOM for Excel
        writer.write('\uFEFF');

        var fileNames = new HashMap<UUID, String>();

        try (var printer = new CSVPrinter(writer, format)) {
            for (var coin : coins) {
                printer.printRecord(CsvMapper.toRecord(
                        coin,
                        fileId -> fileId == null ? "" :
                                fileNames.computeIfAbsent(fileId,
                                                          this::getFileName)
                ));
            }

        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        log.info("Exported {} coin records", coins.size());

        return writer.toString();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public BackupDownload exportCollection() {
        log.info("Exporting complete collection");

        // TODO authorization

        var periods = periodRepository.findAll().stream().map(PeriodMapper::toDto).toList();
        var rulers = rulerRepository.findAll().stream().map(RulerMapper::toDto).toList();
        var coins = coinRepository.findAll().stream().map(CoinMapper::toDto).toList();
        var manifest = new ManifestDTO()
                .format(ManifestDTO.FormatEnum.FABRIC_NUMISMATICS)
                .version(ManifestDTO.VersionEnum.V3)
                .files(new ArrayList<>())
                .serviceVersion(serviceInfoService.getRevision().version())
                .exportedAt(OffsetDateTime.now(ZoneOffset.UTC));

        File storageZip = null;
        File zipFile = null;
        boolean success = false;
        try {
            log.info("Downloading numismatics directory from storage");
            storageZip = directoryApi.downloadDirectory(properties.getStorage().getDirectoryId(), true);
            zipFile = Path.of(properties.getTempDiscRoot(), UUID.randomUUID() + ".tmp").toFile();

            try (var zip = new ZipOutputStream(Files.newOutputStream(zipFile.toPath()))) {
                appendMedia(storageZip, zip, manifest);
                appendJson(zip, "manifest.json", manifest);
                appendJson(zip, "periods.json", periods);
                appendJson(zip, "rulers.json", rulers);
                appendJson(zip, "coins.json", coins);
            }

            checkBackup(coins, rulers, manifest);

            log.info("Exported collection: {} periods, {} rulers, {} coins, {} bytes",
                     periods.size(),
                     rulers.size(),
                     coins.size(),
                     zipFile.length());

            var download = new BackupDownload(zipFile.length(),
                                              zipFile.toPath(),
                                              new FileSystemResource(zipFile));
            success = true;
            return download;

        } catch (IOException | NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        } finally {
            deleteTemporaryFile(storageZip);
            if (!success) {
                deleteTemporaryFile(zipFile);
            }
        }
    }

    private String getFileName(UUID fileId) {
        try {
            return fileApi.getFile(fileId).getName();
        } catch (RestClientException e) {
            log.error("Failed to resolve file name: {}", fileId, e);
            throw new ServiceUnavailableException("Failed to resolve Storage file name", e);
        }
    }

    private void appendJson(ZipOutputStream zip,
                            String name,
                            Object value) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(objectMapper.writeValueAsBytes(value));
        zip.closeEntry();
    }

    private void appendMedia(File storageZip,
                             ZipOutputStream output,
                             ManifestDTO manifest) throws IOException, NoSuchAlgorithmException {
        var directoryCache = new HashMap<UUID, Map<UUID, ItemDTO>>();
        output.putNextEntry(new ZipEntry("media/"));
        output.closeEntry();

        try (var source = new ZipFile(storageZip)) {
            var entries = source.entries();

            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                validateEntryName(entry);
                output.putNextEntry(new ZipEntry("media/" + entry.getName()));

                if (!entry.isDirectory()) {
                    var digest = MessageDigest.getInstance("SHA-256");
                    try (var input = new DigestInputStream(source.getInputStream(entry), digest)) {
                        input.transferTo(output);
                    }
                    var contentHash = HexFormat.of().formatHex(digest.digest());

                    var files = directoryCache.computeIfAbsent(fromEntryName(entry.getName(), 2),
                                                               this::loadDirectoryFiles);

                    var fileId = fromEntryName(entry.getName(), 1);
                    var fileDTO = files.get(fileId);

                    if (fileDTO == null) {
                        // TODO opravit ServiceUnavailableException
                        throw new ServiceUnavailableException("Missing Storage metadata for file: " + fileId, null);
                    }

                    var contentType = fileDTO.getContentType();

                    if (contentType == null || contentType.isBlank()) {
                        contentType = "application/octet-stream";
                    }

                    if (fileDTO.getChecksum() == null) {
                        throw new IllegalStateException("Backup file " + fileDTO.getId() + " is missing checksum");
                    }
                    if (!contentHash.equalsIgnoreCase(fileDTO.getChecksum())) {
                        throw new ChecksumMismatchException("Backup file %s has invalid checksum - %s - %s",
                                                            fileDTO.getId(),
                                                            fileDTO.getChecksum(),
                                                            contentHash);
                    }

                    manifest.addFilesItem(new ManifestFileDTO(
                            fileDTO.getId(),
                            contentType,
                            fileDTO.getChecksum().toLowerCase(Locale.ROOT)));
                }

                output.closeEntry();
            }
        }
    }

    private Map<UUID, ItemDTO> loadDirectoryFiles(UUID dirId) {
        Map<UUID, ItemDTO> files = new HashMap<>();
        ItemListDTO items;
        int page = 0;
        do {
            items = fileApi.listFiles(dirId, null, null, null, null, null, null, null, null, null, null,
                                      1000, page++);
            items.getItems().forEach(item -> files.put(item.getId(), item));
        } while (page < items.getTotalPages());
        return files;
    }

    private UUID fromEntryName(String name, int offset) {
        var parts = name.split("/");

        if (offset == 2 && parts.length == 1) {
            return properties.getStorage().getDirectoryId();
        }

        if (offset < 1 || offset > parts.length) {
            throw new IllegalStateException(
                    "Cannot parse UUID from entry name: " + name
            );
        }

        return UUID.fromString(parts[parts.length - offset]);
    }

    private void checkBackup(List<CoinDTO> coins,
                             List<RulerDTO> rulers,
                             ManifestDTO manifest) {
        var missingIds = new HashSet<UUID>();

        for (var coin : coins) {
            missingIds.add(MapperUtils.unwrap(coin.getPhotoFileId()));
            missingIds.add(MapperUtils.unwrap(coin.getMintMarkFileId()));
        }

        for (var ruler : rulers) {
            missingIds.add(MapperUtils.unwrap(ruler.getPortraitFileId()));
        }

        missingIds.remove(null);

        manifest.getFiles().forEach(file -> missingIds.remove(file.getFileId()));

        if (!missingIds.isEmpty()) {
            // TODO opravit ServiceUnavailableException
            throw new ServiceUnavailableException("Missing collection files: " + missingIds, null);
        }
    }

    private void validateEntryName(ZipEntry entry) {
        var name = entry.getName();

        if (entry.isDirectory()) {
            name = name.substring(0, name.length() - 1);
        }

        for (var part : name.split("/", -1)) {
            var id = UUID.fromString(part);

            if (!id.toString().equals(part)) {
                throw new IllegalStateException("Invalid ZIP entry: " + entry.getName());
            }
        }
    }

    private void deleteTemporaryFile(File file) {
        if (file == null) {
            return;
        }

        try {
            Files.deleteIfExists(file.toPath());
        } catch (IOException e) {
            log.error("Cannot delete temporary file: {}", file, e);
        }
    }

    public record BackupDownload(long size,
                                 Path path,
                                 Resource resource) {
    }
}
