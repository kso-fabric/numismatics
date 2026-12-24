package cz.kso.fabric.numismatics.services;

import cz.kso.fabric.common.exceptions.ServiceUnavailableException;
import cz.kso.fabric.numismatics.api.model.BackupImageDTO;
import cz.kso.fabric.numismatics.api.model.CoinSort;
import cz.kso.fabric.numismatics.api.model.CollectionBackupDTO;
import cz.kso.fabric.numismatics.mappers.CoinMapper;
import cz.kso.fabric.numismatics.mappers.CsvMapper;
import cz.kso.fabric.numismatics.mappers.PeriodMapper;
import cz.kso.fabric.numismatics.mappers.RulerMapper;
import cz.kso.fabric.numismatics.repositories.CoinRepository;
import cz.kso.fabric.numismatics.repositories.PeriodRepository;
import cz.kso.fabric.numismatics.repositories.RulerRepository;
import cz.kso.fabric.numismatics.services.filters.CoinFilter;
import cz.kso.fabric.numismatics.services.filters.CoinSpecification;
import cz.kso.fabric.numismatics.utils.FilterUtils;
import cz.kso.fabric.storage.client.FileApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;

import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExportService {

    private final CoinRepository coinRepository;
    private final PeriodRepository periodRepository;
    private final RulerRepository rulerRepository;
    private final FileApi fileApi;

    @Transactional(readOnly = true)
    public String exportCoinsCsv(CoinFilter filter) {
        log.info("Exporting coins to CSV => {}", filter);

        // TODO authorization

        // TODO validate filter

        var sort = FilterUtils.createSort(filter.sort(),
                                          filter.order(),
                                          CoinSort.CREATED_AT);

        var coins = coinRepository.findAll(CoinSpecification.from(filter),
                                           sort);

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
    public CollectionBackupDTO exportCollection() {
        log.info("Exporting complete collection");

        // TODO authorization

        var periods = periodRepository.findAll();
        var rulers = rulerRepository.findAll();
        var coins = coinRepository.findAll();

        var backup = new CollectionBackupDTO()
                .format(CollectionBackupDTO.FormatEnum.FABRIC_NUMISMATICS)
                .version(CollectionBackupDTO.VersionEnum.NUMBER_1)
                .exportedAt(OffsetDateTime.now(ZoneOffset.UTC))
                .periods(periods.stream()
                                 .map(PeriodMapper::toDto)
                                 .toList())
                .rulers(rulers.stream()
                                .map(RulerMapper::toDto)
                                .toList())
                .coins(coins.stream()
                               .map(CoinMapper::toDto)
                               .toList());

        var fileIds = new LinkedHashSet<UUID>();

        for (var ruler : rulers) {
            fileIds.add(ruler.getPortraitFileId());
        }

        for (var coin : coins) {
            fileIds.add(coin.getPhotoFileId());
            fileIds.add(coin.getMintMarkFileId());
        }

        fileIds.remove(null);

        var images = new ArrayList<BackupImageDTO>();

        for (var fileId : fileIds) {
            images.add(exportImage(fileId));
        }

        backup.setImages(images);

        log.info("Exported collection: {} periods, {} rulers, {} coins, {} images",
                 periods.size(),
                 rulers.size(),
                 coins.size(),
                 images.size());

        return backup;
    }

    private String getFileName(UUID fileId) {
        try {
            return fileApi.getFile(fileId).getName();
        } catch (RestClientException e) {
            log.error("Failed to resolve file name: {}", fileId, e);
            throw new ServiceUnavailableException("Failed to resolve Storage file name", e);
        }
    }

    private BackupImageDTO exportImage(UUID fileId) {
        log.info("Exporting image: {}", fileId);

        File file = null;

        try {
            var metadata = fileApi.getFile(fileId);

            file = fileApi.downloadFile(fileId);

            var content = Files.readAllBytes(file.toPath());
            var base64 = Base64.getEncoder().encodeToString(content);

            return new BackupImageDTO()
                    .fileId(fileId)
                    .fileName(metadata.getName())
                    .contentType(BackupImageDTO.ContentTypeEnum.fromValue(
                            metadata.getContentType()
                    ))
                    .contentBase64(base64);

        } catch (RestClientException | IOException e) {
            log.error("Failed to export image: {}", fileId, e);
            throw new ServiceUnavailableException("Failed to export Storage image", e);

        } finally {
            if (file != null) {
                try {
                    Files.deleteIfExists(file.toPath());
                } catch (IOException e) {
                    log.warn("Failed to delete temporary file: {}", file, e);
                }
            }
        }
    }
}
