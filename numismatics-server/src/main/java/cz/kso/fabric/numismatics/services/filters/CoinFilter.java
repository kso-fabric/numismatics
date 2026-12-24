package cz.kso.fabric.numismatics.services.filters;

import cz.kso.fabric.numismatics.api.model.CoinSort;
import cz.kso.fabric.numismatics.api.model.SortOrder;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

public record CoinFilter(Set<UUID> periodIds,
                         Set<UUID> rulerIds,
                         String mint,
                         String metal,
                         Boolean hasPrice,
                         Boolean hasPhoto,
                         String denomination,
                         String fraction,
                         String mintYear,
                         String rulerName,
                         String mintMaster,
                         String mintMark,
                         String catalogReference,
                         String condition,
                         String prescribedFineness,
                         String purchaseSource,
                         String notes,
                         String defectDescription,
                         Boolean hasMintMarkPhoto,
                         BigDecimal minPurchasePrice,
                         BigDecimal maxPurchasePrice,
                         Long minQuantity,
                         Long maxQuantity,
                         BigDecimal minWeight,
                         BigDecimal maxWeight,
                         BigDecimal minAverageWeight,
                         BigDecimal maxAverageWeight,
                         BigDecimal minDiameter,
                         BigDecimal maxDiameter,
                         BigDecimal minAverageDiameter,
                         BigDecimal maxAverageDiameter,
                         String search,
                         OffsetDateTime createdFrom,
                         OffsetDateTime createdTo,
                         OffsetDateTime updatedFrom,
                         OffsetDateTime updatedTo,
                         CoinSort sort,
                         SortOrder order,
                         Integer limit,
                         Integer page) {
}
