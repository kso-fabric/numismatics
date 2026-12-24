package cz.kso.fabric.numismatics.mappers;

import cz.kso.fabric.numismatics.entities.CoinEntity;
import cz.kso.fabric.numismatics.entities.PeriodEntity;
import cz.kso.fabric.numismatics.entities.RulerEntity;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

public interface CsvMapper {

    static String[] headers() {
        return new String[] {
                "ID",
                "Období",
                "Panovník",
                "Životní_data",
                "Období_vlády",
                "Mincovní_reforma",
                "Nominál",
                "Díl",
                "Rok_ražby",
                "Mincovna",
                "Mincmistr",
                "Mincovní_značka",
                "Katalog_varianta",
                "Stav",
                "Popis_vady",
                "Kov",
                "Předepsaná_jakost",
                "Skutečná_hmotnost_g",
                "Průměrná_hmotnost_g",
                "Skutečná_velikost_mm",
                "Průměrná_velikost_mm",
                "Nákupní_cena_Kč",
                "Zdroj_nákupu",
                "Počet_kusů",
                "Poznámka",
                "Fotografie_soubor",
                "Portret_panovnika",
                "Mincovni_znacka_soubor"
        };
    }

    static Object[] toRecord(
            CoinEntity entity,
            Function<UUID, String> fileNameResolver) {

        var periods = entity.getPeriods().stream()
                .sorted(Comparator
                                .comparing((PeriodEntity p) -> normalize(p.getName()))
                                .thenComparing(PeriodEntity::getId))
                .map(PeriodEntity::getName)
                .collect(Collectors.joining(";"));

        var rulers = entity.getRulers().stream()
                .sorted(Comparator
                                .comparing((RulerEntity r) -> normalize(r.getName()))
                                .thenComparing(RulerEntity::getId))
                .toList();

        return new Object[] {
                entity.getId(),
                text(periods),
                text(joinRulers(rulers, RulerEntity::getName)),
                text(joinRulers(rulers, RulerEntity::getLifeSpan)),
                text(joinRulers(rulers, RulerEntity::getReign)),
                text(joinRulers(rulers, RulerEntity::getMonetaryReform)),
                text(entity.getDenomination()),
                text(entity.getFraction()),
                text(entity.getMintYear()),
                text(entity.getMint()),
                text(entity.getMintMaster()),
                text(entity.getMintMark()),
                text(entity.getCatalogReference()),
                text(entity.getCondition()),
                text(entity.getDefectDescription()),
                text(entity.getMetal()),
                text(entity.getPrescribedFineness()),
                decimal(entity.getWeight()),
                decimal(entity.getAverageWeight()),
                decimal(entity.getDiameter()),
                decimal(entity.getAverageDiameter()),
                decimal(entity.getPurchasePrice()),
                text(entity.getPurchaseSource()),
                entity.getQuantity(),
                text(entity.getNotes()),
                text(fileNameResolver.apply(entity.getPhotoFileId())),
                text(joinRulers(
                        rulers,
                        ruler -> fileNameResolver.apply(ruler.getPortraitFileId())
                )),
                text(fileNameResolver.apply(entity.getMintMarkFileId()))
        };
    }

    private static String joinRulers(
            List<RulerEntity> rulers,
            Function<RulerEntity, String> mapper) {

        return rulers.stream()
                .map(mapper)
                .map(value -> Objects.toString(value, ""))
                .collect(Collectors.joining(";"));
    }

    private static String normalize(String value) {
        return value.strip().toLowerCase(Locale.ROOT);
    }

    private static String decimal(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }

    private static String text(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }

        // CSV formula injection protection

        if (value.startsWith("\t")
                || value.startsWith("\r")
                || value.startsWith("\n")) {
            return "'" + value;
        }

        var stripped = value.stripLeading();

        if (!stripped.isEmpty()) {
            switch (stripped.charAt(0)) {
                case '=', '+', '-', '@' -> {
                    return "'" + value;
                }
            }
        }

        return value;
    }
}
