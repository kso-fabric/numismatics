package cz.kso.fabric.numismatics.utils;

import cz.kso.fabric.numismatics.api.model.SortOrder;
import org.springframework.data.domain.Sort;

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
}
