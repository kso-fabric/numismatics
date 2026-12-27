package cz.kso.fabric.numismatics.services;

import cz.kso.fabric.common.exceptions.ServiceUnavailableException;
import cz.kso.fabric.numismatics.api.model.ManifestDTO;
import cz.kso.fabric.numismatics.api.model.ManifestFileDTO;
import cz.kso.fabric.numismatics.config.StorageConfiguration;
import cz.kso.fabric.numismatics.mappers.CoinMapper;
import cz.kso.fabric.numismatics.mappers.CsvMapper;
import cz.kso.fabric.numismatics.mappers.PeriodMapper;
import cz.kso.fabric.numismatics.mappers.RulerMapper;
import cz.kso.fabric.numismatics.repositories.CoinRepository;
import cz.kso.fabric.numismatics.repositories.PeriodRepository;
import cz.kso.fabric.numismatics.repositories.RulerRepository;
import cz.kso.fabric.numismatics.services.filters.CoinFilter;
import cz.kso.fabric.numismatics.services.filters.CoinSpecification;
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
import tools.jackson.databind.ObjectMapper;

import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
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
    private final StorageConfiguration storageConfiguration;
    private final FileApi fileApi;
    private final DirectoryApi directoryApi;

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
                .serviceVersion("") // TODO dodelat
                .exportedAt(OffsetDateTime.now(ZoneOffset.UTC));

        File storageZip = null;
        try {
            log.info("Downloading numismatics directory from storage");
            storageZip = directoryApi.downloadDirectory(storageConfiguration.getDirectoryId(), true);
            var zipFile = Files.createTempFile("numismatics-", ".zip").toFile();

            try (var zip = new ZipOutputStream(Files.newOutputStream(zipFile.toPath()))) {
                appendMedia(storageZip, zip, manifest);
                appendJson(zip, "manifest.json", manifest);
                appendJson(zip, "periods.json", periods);
                appendJson(zip, "rulers.json", rulers);
                appendJson(zip, "coins.json", coins);
            }

            log.info("Exported collection: {} periods, {} rulers, {} coins, {} bytes",
                     periods.size(),
                     rulers.size(),
                     coins.size(),
                     zipFile.length());

            return new BackupDownload(zipFile.length(),
                                      new FileSystemResource(zipFile));
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            try {
                if (storageZip != null) {
                    Files.deleteIfExists(storageZip.toPath());
                }
            } catch (IOException e) {
                log.error("Cannot delete storageZip file");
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
                             ManifestDTO manifest) throws IOException {
        var directoryCache = new HashMap<UUID, Map<UUID, ItemDTO>>();
        output.putNextEntry(new ZipEntry("media/"));
        output.closeEntry();

        try (var source = new ZipFile(storageZip)) {
            var entries = source.entries();

            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();

                output.putNextEntry(new ZipEntry("media/" + entry.getName()));

                if (!entry.isDirectory()) {
                    try (var input = source.getInputStream(entry)) {
                        input.transferTo(output);
                    }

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

                    assert fileDTO.getChecksum() != null;
                    manifest.addFilesItem(
                            new ManifestFileDTO(fileDTO.getId(),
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
            return storageConfiguration.getDirectoryId();
        }

        if (offset < 1 || offset > parts.length) {
            throw new IllegalStateException(
                    "Cannot parse UUID from entry name: " + name
            );
        }

        return UUID.fromString(parts[parts.length - offset]);
    }

    public record BackupDownload(long size, Resource resource) {
    }
}
