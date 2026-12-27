package cz.kso.fabric.numismatics.utils;

import cz.kso.fabric.common.api.Identifiable;
import cz.kso.fabric.common.exceptions.BadRequestException;
import cz.kso.fabric.common.exceptions.NotFoundException;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

public class MapperUtils {

    public static <T> void applyIfPresent(JsonNullable<T> value, Consumer<T> setter) {
        if (value != null && value.isPresent()) {
            setter.accept(value.orElse(null));
        }
    }

    public static <T> void applyRequiredIfPresent(JsonNullable<T> value,
                                                  Consumer<T> setter,
                                                  String fieldName) {
        if (value == null || !value.isPresent()) {
            return;
        }

        var unwrapped = value.get();
        if (unwrapped == null) {
            throw new BadRequestException("%s cannot be null", fieldName);
        }

        setter.accept(unwrapped);
    }

    public static <T> T unwrap(JsonNullable<T> value) {
        return value == null ? null : value.orElse(null);
    }

    public static <T extends Identifiable<ID>, ID> void applyIfPresentIds(JsonNullable<Set<ID>> ids,
                                                                          JpaRepository<T, ID> repository,
                                                                          Consumer<Set<T>> setter,
                                                                          String entityName) {
        if (ids == null || !ids.isPresent()) {
            return;
        }

        var requestedIds = ids.get();

        if (requestedIds == null) {
            throw new BadRequestException("IDs cannot be null");
        }

        var entities = findAllRequiredById(ids.get(), repository, entityName);
        setter.accept(entities);
    }

    public static <T extends Identifiable<ID>, ID> Set<T> findAllRequiredById(Set<ID> ids,
                                                                              JpaRepository<T, ID> repository,
                                                                              String entityName) {
        var entities = repository.findAllById(ids);
        var missingIds = new HashSet<>(ids);

        entities.forEach(entity -> missingIds.remove(entity.getId()));

        if (!missingIds.isEmpty()) {
            throw new NotFoundException("%s not found: %s", entityName, missingIds);
        }

        return new HashSet<>(entities);
    }
}
