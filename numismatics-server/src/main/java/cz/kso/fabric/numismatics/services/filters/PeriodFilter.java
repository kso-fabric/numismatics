package cz.kso.fabric.numismatics.services.filters;

import cz.kso.fabric.numismatics.api.model.PeriodSort;
import cz.kso.fabric.numismatics.api.model.SortOrder;

import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

public record PeriodFilter(String name,
                           String shortName,
                           String defaultMint,
                           String defaultMetal,
                           Set<UUID> rulerIds,
                           UUID defaultRuler,
                           String defaultNominal,
                           OffsetDateTime createdFrom,
                           OffsetDateTime createdTo,
                           OffsetDateTime updatedFrom,
                           OffsetDateTime updatedTo,
                           PeriodSort sort,
                           SortOrder order,
                           Integer limit,
                           Integer page) {
}
