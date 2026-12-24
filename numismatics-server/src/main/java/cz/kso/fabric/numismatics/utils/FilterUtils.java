package cz.kso.fabric.numismatics.utils;

import cz.kso.fabric.common.exceptions.BadRequestException;
import cz.kso.fabric.numismatics.api.model.SortOrder;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Nulls;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.OffsetDateTime;
import java.util.Locale;

public interface FilterUtils {

    static String toCamelCase(Enum<?> value) {
        var parts = value.name().toLowerCase(Locale.ROOT).split("_");
        var result = new StringBuilder(parts[0]);

        for (int i = 1; i < parts.length; i++) {
            result.append(Character.toUpperCase(parts[i].charAt(0)))
                    .append(parts[i].substring(1));
        }

        return result.toString();
    }

    static <E extends Enum<E>> Sort createSort(E sort, SortOrder order, E defaultSort) {
        sort = sort == null
                ? defaultSort
                : sort;

        var direction = order == SortOrder.DESC
                ? Sort.Direction.DESC
                : Sort.Direction.ASC;

        var property = FilterUtils.toCamelCase(sort);

        return Sort.by(
                new Sort.Order(direction, property),
                Sort.Order.asc("id")
        );
    }

    static <T> Specification<T> sortBy(Sort sort) {
        return (root, query, cb) -> {
            // Sorting must never affect the total count.
            if (query == null || !root.getJavaType().equals(query.getResultType())) {
                return cb.conjunction();
            }

            query.orderBy(sort.stream()
                    .map(order -> {
                        var property = root.get(order.getProperty());
                        return order.isDescending()
                                ? cb.desc(property, Nulls.LAST)
                                : cb.asc(property, Nulls.LAST);
                    })
                    .toList());

            return cb.conjunction();
        };
    }

    static <T> Specification<T> sortByLinkedName(String association, SortOrder order) {
        return (root, query, cb) -> {
            // The count query must not join or group entities.
            if (query == null || !root.getJavaType().equals(query.getResultType())) {
                return cb.conjunction();
            }

            var linked = root.join(association, JoinType.LEFT);
            var name = cb.least(cb.lower(cb.trim(linked.<String>get("name"))));

            // PostgreSQL permits selecting the entity columns when grouping by its PK.
            // MIN of the normalized linked names is the same key for ASC and DESC.
            query.groupBy(root.get("id"));
            query.orderBy(
                    order == SortOrder.DESC
                            ? cb.desc(name, Nulls.LAST)
                            : cb.asc(name, Nulls.LAST),
                    cb.asc(root.get("id"))
            );

            return cb.conjunction();
        };
    }

    static <T extends Comparable<? super T>> void validateRange(T min, T max, String field) {
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new BadRequestException("Invalid range: %s", field);
        }
    }

    static void validateDateRange(OffsetDateTime from, OffsetDateTime to, String field) {
        if (from != null && to != null) {
            validateRange(from.toInstant(), to.toInstant(), field);
        }
    }
}
