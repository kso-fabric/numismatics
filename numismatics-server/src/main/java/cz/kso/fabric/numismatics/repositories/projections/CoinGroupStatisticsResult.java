package cz.kso.fabric.numismatics.repositories.projections;

import java.math.BigDecimal;

public record CoinGroupStatisticsResult(String label,
                                        Long recordCount,
                                        Long coinCount,
                                        Long pricedRecordCount,
                                        BigDecimal totalPurchasePrice
) {
}
