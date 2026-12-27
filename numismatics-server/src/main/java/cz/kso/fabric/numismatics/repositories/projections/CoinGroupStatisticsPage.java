package cz.kso.fabric.numismatics.repositories.projections;

import org.springframework.data.domain.Page;

public record CoinGroupStatisticsPage(Page<CoinGroupStatisticsResult> page,
                                      long totalCoinCount
) {
}
