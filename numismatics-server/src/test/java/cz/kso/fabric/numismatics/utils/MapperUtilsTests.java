package cz.kso.fabric.numismatics.utils;

import cz.kso.fabric.common.exceptions.BadRequestException;
import cz.kso.fabric.common.exceptions.NotFoundException;
import cz.kso.fabric.numismatics.entities.PeriodEntity;
import cz.kso.fabric.numismatics.repositories.PeriodRepository;
import org.junit.jupiter.api.Test;
import org.openapitools.jackson.nullable.JsonNullable;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MapperUtilsTests {

    @Test
    void applyIfPresent_Undefined_KeepsValue() {
        var value = new AtomicReference<>("original");
        MapperUtils.applyIfPresent(JsonNullable.<String>undefined(), value::set);
        assertEquals("original", value.get());
    }

    @Test
    void applyIfPresent_ExplicitNull_ClearsValue() {
        var value = new AtomicReference<>("original");
        MapperUtils.applyIfPresent(JsonNullable.<String>of(null), value::set);
        assertNull(value.get());
    }

    @Test
    void applyIfPresent_Value_ReplacesOriginal() {
        var value = new AtomicReference<>("original");
        MapperUtils.applyIfPresent(JsonNullable.of("updated"), value::set);
        assertEquals("updated", value.get());
    }

    @Test
    void applyIfPresentIds_Undefined_DoesNotQueryRepository() {
        var repository = mock(PeriodRepository.class);
        var original = Set.of(period(UUID.randomUUID()));
        var target = new AtomicReference<>(original);

        MapperUtils.applyIfPresentIds(JsonNullable.undefined(), repository,
                                      target::set, "Periods");

        assertSame(original, target.get());
        verifyNoInteractions(repository);
    }

    @Test
    void applyIfPresentIds_ExplicitNull_RejectsBeforeQuery() {
        var repository = mock(PeriodRepository.class);
        var target = new AtomicReference<Set<PeriodEntity>>(Set.of());

        assertThrows(BadRequestException.class, () ->
                MapperUtils.applyIfPresentIds(JsonNullable.of(null), repository,
                                              target::set, "Periods"));
        verifyNoInteractions(repository);
    }

    @Test
    void applyIfPresentIds_MissingId_ReportsMissingUuidAndDoesNotMutate() {
        var repository = mock(PeriodRepository.class);
        var present = period(UUID.randomUUID());
        var missing = UUID.randomUUID();
        var requested = Set.of(present.getId(), missing);
        when(repository.findAllById(requested)).thenReturn(List.of(present));

        var original = Set.of(period(UUID.randomUUID()));
        var target = new AtomicReference<>(original);

        var exception = assertThrows(NotFoundException.class, () ->
                MapperUtils.applyIfPresentIds(JsonNullable.of(requested), repository,
                                              target::set, "Periods"));

        assertTrue(exception.getMessage().contains(missing.toString()));
        assertSame(original, target.get());
    }

    @Test
    void applyIfPresentIds_ExistingIds_ReplacesSet() {
        var repository = mock(PeriodRepository.class);
        var entity = period(UUID.randomUUID());
        var requested = Set.of(entity.getId());
        when(repository.findAllById(requested)).thenReturn(List.of(entity));
        var target = new AtomicReference<>(Set.of(period(UUID.randomUUID())));

        MapperUtils.applyIfPresentIds(JsonNullable.of(requested), repository,
                                      target::set, "Periods");

        assertEquals(Set.of(entity), target.get());
    }

    @Test
    void applyIfPresentIds_EmptySet_ClearsMembership() {
        var repository = mock(PeriodRepository.class);
        Set<UUID> requested = Set.of();
        when(repository.findAllById(requested)).thenReturn(List.of());
        var target = new AtomicReference<>(Set.of(period(UUID.randomUUID())));

        MapperUtils.applyIfPresentIds(JsonNullable.of(requested), repository,
                                      target::set, "Periods");

        assertTrue(target.get().isEmpty());
    }

    @Test
    void unwrap_DefinedAndUndefinedAndNull_ReturnsPlainValue() {
        var id = UUID.randomUUID();
        assertEquals(id, MapperUtils.unwrap(JsonNullable.of(id)));
        assertNull(MapperUtils.unwrap(JsonNullable.<UUID>undefined()));
        assertNull(MapperUtils.unwrap(JsonNullable.<UUID>of(null)));
        assertNull(MapperUtils.<UUID>unwrap(null));
    }

    private PeriodEntity period(UUID id) {
        var entity = new PeriodEntity();
        entity.setId(id);
        return entity;
    }
}
