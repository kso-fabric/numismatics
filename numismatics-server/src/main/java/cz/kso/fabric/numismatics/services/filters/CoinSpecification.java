package cz.kso.fabric.numismatics.services.filters;

import cz.kso.fabric.numismatics.api.model.CoinSort;
import cz.kso.fabric.numismatics.entities.CoinEntity;
import cz.kso.fabric.numismatics.utils.FilterUtils;
import jakarta.persistence.criteria.*;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class CoinSpecification {

    private CoinSpecification() {
    }

    public static Specification<CoinEntity> from(CoinFilter filter) {
        FilterUtils.validateRange(filter.minPurchasePrice(), filter.maxPurchasePrice(), "minPurchasePrice/maxPurchasePrice");
        FilterUtils.validateRange(filter.minQuantity(), filter.maxQuantity(), "minQuantity/maxQuantity");
        FilterUtils.validateRange(filter.minWeight(), filter.maxWeight(), "minWeight/maxWeight");
        FilterUtils.validateRange(filter.minAverageWeight(), filter.maxAverageWeight(), "minAverageWeight/maxAverageWeight");
        FilterUtils.validateRange(filter.minDiameter(), filter.maxDiameter(), "minDiameter/maxDiameter");
        FilterUtils.validateRange(filter.minAverageDiameter(), filter.maxAverageDiameter(), "minAverageDiameter/maxAverageDiameter");
        FilterUtils.validateDateRange(filter.createdFrom(), filter.createdTo(), "createdFrom/createdTo");
        FilterUtils.validateDateRange(filter.updatedFrom(), filter.updatedTo(), "updatedFrom/updatedTo");

        return (root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();

            // Period membership
            if (filter.periodIds() != null && !filter.periodIds().isEmpty()) {
                var subquery = query.subquery(Integer.class);
                var coin = subquery.correlate(root);
                var period = coin.join("periods");

                subquery.select(cb.literal(1));
                subquery.where(period.get("id").in(filter.periodIds()));

                predicates.add(cb.exists(subquery));
            }

            // Ruler membership
            if (filter.rulerIds() != null && !filter.rulerIds().isEmpty()) {
                var subquery = query.subquery(Integer.class);
                var coin = subquery.correlate(root);
                var ruler = coin.join("rulers");

                subquery.select(cb.literal(1));
                subquery.where(ruler.get("id").in(filter.rulerIds()));

                predicates.add(cb.exists(subquery));
            }

            // Ruler name
            if (filter.rulerName() != null) {
                predicates.add(rulerNameMatches(
                        root, query, cb, filter.rulerName()
                ));
            }

            // Exact text filters
            addEquals(predicates, cb, root.get("mint"), filter.mint());
            addEquals(predicates, cb, root.get("metal"), filter.metal());
            addEquals(predicates, cb, root.get("fraction"), filter.fraction());

            // Substring filters
            addContains(predicates, cb, root.get("denomination"), filter.denomination());
            addContains(predicates, cb, root.get("mintYear"), filter.mintYear());
            addContains(predicates, cb, root.get("mintMaster"), filter.mintMaster());
            addContains(predicates, cb, root.get("mintMark"), filter.mintMark());
            addContains(predicates, cb, root.get("catalogReference"), filter.catalogReference());
            addContains(predicates, cb, root.get("condition"), filter.condition());
            addContains(predicates, cb, root.get("prescribedFineness"), filter.prescribedFineness());
            addContains(predicates, cb, root.get("purchaseSource"), filter.purchaseSource());
            addContains(predicates, cb, root.get("notes"), filter.notes());
            addContains(predicates, cb, root.get("defectDescription"), filter.defectDescription());

            // Presence filters
            addPresence(predicates, cb, root.get("purchasePrice"), filter.hasPrice());
            addPresence(predicates, cb, root.get("photoFileId"), filter.hasPhoto());
            addPresence(predicates, cb, root.get("mintMarkFileId"), filter.hasMintMarkPhoto());

            // Numeric ranges
            addRange(
                    predicates, cb, root.<BigDecimal>get("purchasePrice"),
                    filter.minPurchasePrice(), filter.maxPurchasePrice()
            );

            addRange(
                    predicates, cb, root.<Long>get("quantity"),
                    filter.minQuantity(), filter.maxQuantity()
            );

            addRange(
                    predicates, cb, root.<BigDecimal>get("weight"),
                    filter.minWeight(), filter.maxWeight()
            );

            addRange(
                    predicates, cb, root.<BigDecimal>get("averageWeight"),
                    filter.minAverageWeight(), filter.maxAverageWeight()
            );

            addRange(
                    predicates, cb, root.<BigDecimal>get("diameter"),
                    filter.minDiameter(), filter.maxDiameter()
            );

            addRange(
                    predicates, cb, root.<BigDecimal>get("averageDiameter"),
                    filter.minAverageDiameter(), filter.maxAverageDiameter()
            );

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

            // Full-text substring search
            if (filter.search() != null) {
                var pattern = likePattern(filter.search());

                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("denomination")), pattern, '\\'),
                        cb.like(cb.lower(root.get("mintYear")), pattern, '\\'),
                        cb.like(cb.lower(root.get("mint")), pattern, '\\'),
                        cb.like(cb.lower(root.get("mintMaster")), pattern, '\\'),
                        cb.like(cb.lower(root.get("catalogReference")), pattern, '\\'),
                        cb.like(cb.lower(root.get("condition")), pattern, '\\'),
                        cb.like(cb.lower(root.get("purchaseSource")), pattern, '\\'),
                        cb.like(cb.lower(root.get("notes")), pattern, '\\'),
                        rulerNameMatches(root, query, cb, filter.search())
                ));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<CoinEntity> sorted(CoinFilter filter) {
        var specification = from(filter);
        var sort = filter.sort() == null ? CoinSort.CREATED_AT : filter.sort();

        return switch (sort) {
            case PERIOD_NAME -> specification.and(FilterUtils.sortByLinkedName("periods", filter.order()));
            case RULER_NAME -> specification.and(FilterUtils.sortByLinkedName("rulers", filter.order()));
            default -> specification.and(FilterUtils.sortBy(
                    FilterUtils.createSort(sort, filter.order(), CoinSort.CREATED_AT)
            ));
        };
    }

    private static void addEquals(
            List<Predicate> predicates,
            CriteriaBuilder cb,
            Expression<String> field,
            String value
    ) {
        if (value != null) {
            predicates.add(cb.equal(
                    cb.lower(field),
                    value.toLowerCase(Locale.ROOT)
            ));
        }
    }

    private static void addContains(
            List<Predicate> predicates,
            CriteriaBuilder cb,
            Expression<String> field,
            String value
    ) {
        if (value != null) {
            predicates.add(cb.like(
                    cb.lower(field),
                    likePattern(value),
                    '\\'
            ));
        }
    }

    private static void addPresence(
            List<Predicate> predicates,
            CriteriaBuilder cb,
            Expression<?> field,
            Boolean present
    ) {
        if (present != null) {
            predicates.add(present
                                   ? cb.isNotNull(field)
                                   : cb.isNull(field));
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

    private static Predicate rulerNameMatches(
            Root<CoinEntity> root,
            CriteriaQuery<?> query,
            CriteriaBuilder cb,
            String name
    ) {
        var subquery = query.subquery(Integer.class);
        var coin = subquery.correlate(root);
        var ruler = coin.join("rulers");

        subquery.select(cb.literal(1));
        subquery.where(cb.like(
                cb.lower(ruler.get("name")),
                likePattern(name),
                '\\'
        ));

        return cb.exists(subquery);
    }

    private static Instant toInstant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }

    private static String likePattern(String value) {
        return "%" + escapeLike(value.toLowerCase(Locale.ROOT)) + "%";
    }

    private static String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
