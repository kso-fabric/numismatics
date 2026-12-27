package cz.kso.fabric.numismatics.controllers;

import cz.kso.fabric.numismatics.api.ExportApi;
import cz.kso.fabric.numismatics.api.model.CoinSort;
import cz.kso.fabric.numismatics.api.model.SortOrder;
import cz.kso.fabric.numismatics.controllers.interceptors.TemporaryFileInterceptor;
import cz.kso.fabric.numismatics.services.ExportService;
import cz.kso.fabric.numismatics.services.filters.CoinFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

@RestController
public class ExportController implements ExportApi {

    private final ExportService exportService;
    private final HttpServletRequest request;

    public ExportController(ExportService exportService, HttpServletRequest request) {
        this.exportService = exportService;
        this.request = request;
    }

    @Override
    public ResponseEntity<String> exportCoinsCsv(@Nullable Set<UUID> periodIds,
                                                 @Nullable Set<UUID> rulerIds,
                                                 @Nullable String mint,
                                                 @Nullable String metal,
                                                 @Nullable Boolean hasPrice,
                                                 @Nullable Boolean hasPhoto,
                                                 @Nullable String denomination,
                                                 @Nullable String fraction,
                                                 @Nullable String mintYear,
                                                 @Nullable String rulerName,
                                                 @Nullable String mintMaster,
                                                 @Nullable String mintMark,
                                                 @Nullable String catalogReference,
                                                 @Nullable String condition,
                                                 @Nullable String prescribedFineness,
                                                 @Nullable String purchaseSource,
                                                 @Nullable String notes,
                                                 @Nullable String defectDescription,
                                                 @Nullable Boolean hasMintMarkPhoto,
                                                 @Nullable BigDecimal minPurchasePrice,
                                                 @Nullable BigDecimal maxPurchasePrice,
                                                 @Nullable Long minQuantity,
                                                 @Nullable Long maxQuantity,
                                                 @Nullable BigDecimal minWeight,
                                                 @Nullable BigDecimal maxWeight,
                                                 @Nullable BigDecimal minAverageWeight,
                                                 @Nullable BigDecimal maxAverageWeight,
                                                 @Nullable BigDecimal minDiameter,
                                                 @Nullable BigDecimal maxDiameter,
                                                 @Nullable BigDecimal minAverageDiameter,
                                                 @Nullable BigDecimal maxAverageDiameter,
                                                 @Nullable String search,
                                                 @Nullable OffsetDateTime createdFrom,
                                                 @Nullable OffsetDateTime createdTo,
                                                 @Nullable OffsetDateTime updatedFrom,
                                                 @Nullable OffsetDateTime updatedTo,
                                                 CoinSort sort,
                                                 SortOrder order) {
        var filter = new CoinFilter(
                periodIds,
                rulerIds,
                mint,
                metal,
                hasPrice,
                hasPhoto,
                denomination,
                fraction,
                mintYear,
                rulerName,
                mintMaster,
                mintMark,
                catalogReference,
                condition,
                prescribedFineness,
                purchaseSource,
                notes,
                defectDescription,
                hasMintMarkPhoto,
                minPurchasePrice,
                maxPurchasePrice,
                minQuantity,
                maxQuantity,
                minWeight,
                maxWeight,
                minAverageWeight,
                maxAverageWeight,
                minDiameter,
                maxDiameter,
                minAverageDiameter,
                maxAverageDiameter,
                search,
                createdFrom,
                createdTo,
                updatedFrom,
                updatedTo,
                sort,
                order,
                null,
                null
        );

        return ResponseEntity.ok()
                .contentType(new MediaType("text",
                                           "csv",
                                           StandardCharsets.UTF_8))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("numismatics.csv")
                                .build()
                                .toString()
                )
                .body(exportService.exportCoinsCsv(filter));
    }

    @Override
    public ResponseEntity<Resource> exportCollection() {
        var backupDownload = exportService.exportCollection();

        request.setAttribute(TemporaryFileInterceptor.TEMP_FILE,
                             backupDownload.path());

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .contentLength(backupDownload.size())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("numismatics-backup.zip")
                                .build()
                                .toString()
                )
                .body(backupDownload.resource());
    }
}
