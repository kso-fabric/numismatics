package cz.kso.fabric.numismatics.services.filters;

import cz.kso.fabric.numismatics.api.model.PeriodSort;
import cz.kso.fabric.numismatics.api.model.SortOrder;

import java.time.Instant;

public record PeriodFilter(String name,
                           String shortName,
                           String legacyKey,
                           String defaultMint,
                           String defaultMetal,
                           Instant createdFrom,
                           Instant createdTo,
                           Instant updatedFrom,
                           Instant updatedTo,
                           PeriodSort sort,
                           SortOrder order,
                           Integer limit,
                           Integer page) {
}
