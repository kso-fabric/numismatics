package cz.kso.fabric.numismatics.controllers;

import cz.kso.fabric.numismatics.api.RulerApi;
import cz.kso.fabric.numismatics.api.model.CreateRulerRequest;
import cz.kso.fabric.numismatics.api.model.RulerDTO;
import cz.kso.fabric.numismatics.api.model.RulerListDTO;
import cz.kso.fabric.numismatics.api.model.RulerSort;
import cz.kso.fabric.numismatics.api.model.SortOrder;
import cz.kso.fabric.numismatics.api.model.UpdateRulerRequest;
import cz.kso.fabric.numismatics.services.RulerService;
import cz.kso.fabric.numismatics.services.filters.RulerFilter;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

@RestController
public class RulerController implements RulerApi {

    private final RulerService rulerService;

    public RulerController(RulerService rulerService) {
        this.rulerService = rulerService;
    }

    @Override
    public ResponseEntity<RulerDTO> createRuler(CreateRulerRequest createRulerRequest) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(rulerService.createRuler(createRulerRequest));
    }

    @Override
    public ResponseEntity<Void> deleteRuler(UUID id) {
        rulerService.deleteRuler(id);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<Void> deleteRulerPortrait(UUID id) {
        rulerService.deleteRulerPortrait(id);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<RulerDTO> getRuler(UUID id) {
        return ResponseEntity.ok(rulerService.getRuler(id));
    }

    @Override
    public ResponseEntity<Resource> getRulerPortrait(UUID id) {
        return ResponseEntity.ok(rulerService.getRulerPortrait(id));
    }

    @Override
    public ResponseEntity<RulerListDTO> listRulers(@Nullable Set<UUID> periodIds,
                                                   @Nullable String name,
                                                   @Nullable String lifeSpan,
                                                   @Nullable String reign,
                                                   @Nullable String monetaryReform,
                                                   @Nullable Boolean hasPortrait,
                                                   @Nullable String search,
                                                   @Nullable OffsetDateTime createdFrom,
                                                   @Nullable OffsetDateTime createdTo,
                                                   @Nullable OffsetDateTime updatedFrom,
                                                   @Nullable OffsetDateTime updatedTo,
                                                   RulerSort sort,
                                                   SortOrder order,
                                                   Integer limit,
                                                   Integer page) {
        return ResponseEntity.ok(rulerService.listRulers(new RulerFilter(
                periodIds,
                name,
                lifeSpan,
                reign,
                monetaryReform,
                hasPortrait,
                search,
                createdFrom,
                createdTo,
                updatedFrom,
                updatedTo,
                sort,
                order,
                limit,
                page)));
    }

    @Override
    public ResponseEntity<RulerDTO> putRulerPortrait(String xContentType,
                                                     UUID id,
                                                     Resource body,
                                                     @Nullable String xContentSHA256) {
        try {
            return ResponseEntity.ok(rulerService.uploadRulerPortrait(id,
                                                                      body,
                                                                      xContentSHA256,
                                                                      xContentType));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public ResponseEntity<RulerDTO> updateRuler(UUID id, UpdateRulerRequest updateRulerRequest) {
        return ResponseEntity.ok(rulerService.updateRuler(id, updateRulerRequest));
    }
}
