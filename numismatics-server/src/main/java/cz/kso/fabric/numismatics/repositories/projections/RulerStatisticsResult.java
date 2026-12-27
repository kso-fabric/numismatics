package cz.kso.fabric.numismatics.repositories.projections;

import java.math.BigDecimal;
import java.util.UUID;

public record RulerStatisticsResult(UUID rulerId,
                                    String rulerName,
                                    Long recordCount,
                                    Long coinCount,
                                    Long pricedRecordCount,
                                    BigDecimal totalPurchasePrice) {
}
