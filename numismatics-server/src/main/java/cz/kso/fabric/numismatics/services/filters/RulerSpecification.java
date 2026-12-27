package cz.kso.fabric.numismatics.services.filters;

import cz.kso.fabric.numismatics.api.model.RulerSort;
import cz.kso.fabric.numismatics.entities.RulerEntity;
import cz.kso.fabric.numismatics.utils.FilterUtils;
import jakarta.persistence.criteria.*;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class RulerSpecification {

    private RulerSpecification() {
    }

    public static Specification<RulerEntity> from(RulerFilter filter) {
        FilterUtils.validateDateRange(filter.createdFrom(), filter.createdTo(), "createdFrom/createdTo");
        FilterUtils.validateDateRange(filter.updatedFrom(), filter.updatedTo(), "updatedFrom/updatedTo");

        return (root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();

            // Period membership
            if (filter.periodIds() != null && !filter.periodIds().isEmpty()) {
                var subquery = query.subquery(Integer.class);
                var ruler = subquery.correlate(root);
                var period = ruler.join("periods");

                subquery.select(cb.literal(1));
                subquery.where(period.get("id").in(filter.periodIds()));

                predicates.add(cb.exists(subquery));
            }

            // Substring filters
            addContains(predicates, cb, root.get("name"), filter.name());
            addContains(predicates, cb, root.get("lifeSpan"), filter.lifeSpan());
            addContains(predicates, cb, root.get("reign"), filter.reign());
            addContains(predicates, cb, root.get("monetaryReform"), filter.monetaryReform());

            // Portrait
            if (filter.hasPortrait() != null) {
                predicates.add(filter.hasPortrait()
                                       ? cb.isNotNull(root.get("portraitFileId"))
                                       : cb.isNull(root.get("portraitFileId")));
            }

            // Search
            addContains(predicates, cb, root.get("name"), filter.search());

            // Creation timestamp
            addRange(
                    predicates, cb, root.<Instant>get("createdAt"),
                    toInstant(filter.createdFrom()),
                    toInstant(filter.createdTo())
            );

            // Modification timestamp
            addRange(
                    predicates, cb, root.<Instant>get("updatedAt"),
                    toInstant(filter.updatedFrom()),
                    toInstant(filter.updatedTo())
            );

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<RulerEntity> sorted(RulerFilter filter) {
        var specification = from(filter);
        var sort = filter.sort() == null ? RulerSort.NAME : filter.sort();

        if (sort == RulerSort.PERIOD_NAME) {
            return specification.and(FilterUtils.sortByLinkedName("periods", filter.order()));
        }

        return specification.and(FilterUtils.sortBy(
                FilterUtils.createSort(sort, filter.order(), RulerSort.NAME)
        ));
    }

    private static void addContains(
            List<Predicate> predicates,
            CriteriaBuilder cb,
            Expression<String> field,
            String value
    ) {
        if (value != null) {
            var pattern = "%"
                    + escapeLike(value.toLowerCase(Locale.ROOT))
                    + "%";

            predicates.add(cb.like(
                    cb.lower(field),
                    pattern,
                    '\\'
            ));
        }
    }

    private static <T extends Comparable<? super T>> void addRange(
            List<Predicate> predicates,
            CriteriaBuilder cb,
            Expression<T> field,
            T min,
            T max
    ) {
        if (min != null) {
            predicates.add(cb.greaterThanOrEqualTo(field, min));
        }

        if (max != null) {
            predicates.add(cb.lessThanOrEqualTo(field, max));
        }
    }

    private static Instant toInstant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }

    private static String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
