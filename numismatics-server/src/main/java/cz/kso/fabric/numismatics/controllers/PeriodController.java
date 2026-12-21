package cz.kso.fabric.numismatics.controllers;

import cz.kso.fabric.numismatics.api.PeriodApi;
import cz.kso.fabric.numismatics.api.model.CreatePeriodRequest;
import cz.kso.fabric.numismatics.api.model.PeriodDTO;
import cz.kso.fabric.numismatics.api.model.PeriodListDTO;
import cz.kso.fabric.numismatics.api.model.PeriodSort;
import cz.kso.fabric.numismatics.api.model.SortOrder;
import cz.kso.fabric.numismatics.api.model.UpdatePeriodRequest;
import cz.kso.fabric.numismatics.services.filters.PeriodFilter;
import cz.kso.fabric.numismatics.services.filters.PeriodService;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

@RestController
public class PeriodController implements PeriodApi {

    private final PeriodService periodService;

    public PeriodController(PeriodService periodService) {
        this.periodService = periodService;
    }

    @Override
    public ResponseEntity<PeriodDTO> createPeriod(CreatePeriodRequest createPeriodRequest) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(periodService.createPeriod(createPeriodRequest));
    }

    @Override
    public ResponseEntity<Void> deletePeriod(UUID id) {
        periodService.deletePeriod(id);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<PeriodDTO> getPeriod(UUID id) {
        return ResponseEntity.ok(periodService.getPeriod(id));
    }

    @Override
    public ResponseEntity<PeriodListDTO> listPeriods(@Nullable String name,
                                                     @Nullable String shortName,
                                                     @Nullable String legacyKey,
                                                     @Nullable String defaultMint,
                                                     @Nullable String defaultMetal,
                                                     @Nullable Set<UUID> rulerIds,
                                                     @Nullable UUID defaultRuler,
                                                     @Nullable String defaultNominal,
                                                     @Nullable OffsetDateTime createdFrom,
                                                     @Nullable OffsetDateTime createdTo,
                                                     @Nullable OffsetDateTime updatedFrom,
                                                     @Nullable OffsetDateTime updatedTo,
                                                     PeriodSort sort,
                                                     SortOrder order,
                                                     Integer limit,
                                                     Integer page) {
        return ResponseEntity.ok(periodService.listPeriods(new PeriodFilter(
                name,
                shortName,
                legacyKey,
                defaultMint,
                defaultMetal,
                rulerIds,
                defaultRuler,
                defaultNominal,
                createdFrom,
                createdTo,
                updatedFrom,
                updatedTo,
                sort,
                order,
                limit,
                page
        )));
    }

    @Override
    public ResponseEntity<PeriodDTO> updatePeriod(UUID id, UpdatePeriodRequest updatePeriodRequest) {
        return null;
    }
}
