package cz.kso.fabric.numismatics.services.filters;

import cz.kso.fabric.numismatics.api.model.RulerSort;
import cz.kso.fabric.numismatics.api.model.SortOrder;

import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

public record RulerFilter(Set<UUID> periodIds,
                          String name,
                          String lifeSpan,
                          String reign,
                          String monetaryReform,
                          Boolean hasPortrait,
                          String search,
                          OffsetDateTime createdFrom,
                          OffsetDateTime createdTo,
                          OffsetDateTime updatedFrom,
                          OffsetDateTime updatedTo,
                          RulerSort sort,
                          SortOrder order,
                          Integer limit,
                          Integer page) {
}
