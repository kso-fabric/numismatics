package cz.kso.fabric.numismatics.services.filters;

import cz.kso.fabric.numismatics.entities.PeriodEntity;
import cz.kso.fabric.numismatics.entities.RulerEntity;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Locale;

public final class PeriodSpecification {

    private PeriodSpecification() {
    }

    public static Specification<PeriodEntity> from(PeriodFilter filter) {
        return (root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();

            // Name
            if (filter.name() != null) {
                var pattern = "%"
                        + escapeLike(filter.name().toLowerCase(Locale.ROOT))
                        + "%";

                predicates.add(cb.like(
                        cb.lower(root.get("name")),
                        pattern,
                        '\\'
                ));
            }

            // Short name
            if (filter.shortName() != null) {
                var pattern = "%"
                        + escapeLike(filter.shortName().toLowerCase(Locale.ROOT))
                        + "%";

                predicates.add(cb.like(
                        cb.lower(root.get("shortName")),
                        pattern,
                        '\\'
                ));
            }

            // Legacy key
            if (filter.legacyKey() != null) {
                predicates.add(cb.equal(
                        cb.lower(root.get("legacyKey")),
                        filter.legacyKey().toLowerCase(Locale.ROOT)
                ));
            }

            // Default mint
            if (filter.defaultMint() != null) {
                predicates.add(cb.equal(
                        cb.lower(root.get("defaultMint")),
                        filter.defaultMint().toLowerCase(Locale.ROOT)
                ));
            }

            // Default metal
            if (filter.defaultMetal() != null) {
                predicates.add(cb.equal(
                        cb.lower(root.get("defaultMetal")),
                        filter.defaultMetal().toLowerCase(Locale.ROOT)
                ));
            }

            // Default ruler
            if (filter.defaultRuler() != null) {
                predicates.add(cb.equal(
                        root.get("defaultRuler"),
                        filter.defaultRuler()
                ));
            }

            // Default nominal
            if (filter.defaultNominal() != null) {
                predicates.add(cb.equal(
                        cb.lower(root.get("defaultNominal")),
                        filter.defaultNominal().toLowerCase(Locale.ROOT)
                ));
            }

            // Ruler membership
            if (filter.rulerIds() != null && !filter.rulerIds().isEmpty()) {
                var subquery = query.subquery(Integer.class);
                var ruler = subquery.from(RulerEntity.class);
                var period = ruler.join("periods");

                subquery.select(cb.literal(1));
                subquery.where(
                        cb.equal(period.get("id"), root.get("id")),
                        ruler.get("id").in(filter.rulerIds())
                );

                predicates.add(cb.exists(subquery));
            }

            // Creation timestamp
            if (filter.createdFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(
                        root.get("createdAt"),
                        filter.createdFrom().toInstant()
                ));
            }

            if (filter.createdTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(
                        root.get("createdAt"),
                        filter.createdTo().toInstant()
                ));
            }

            // Modification timestamp
            if (filter.updatedFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(
                        root.get("updatedAt"),
                        filter.updatedFrom().toInstant()
                ));
            }

            if (filter.updatedTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(
                        root.get("updatedAt"),
                        filter.updatedTo().toInstant()
                ));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
