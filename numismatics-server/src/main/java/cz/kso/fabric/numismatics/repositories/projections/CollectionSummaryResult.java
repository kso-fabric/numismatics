package cz.kso.fabric.numismatics.repositories.projections;

import java.math.BigDecimal;

public record CollectionSummaryResult(Long recordCount,
                                      Long coinCount,
                                      Long pricedRecordCount,
                                      Long rulerCount,
                                      Long mintCount,
                                      Long coinPhotoCount,
                                      Long rulerPortraitCount,
                                      Long mintMarkPhotoCount,
                                      BigDecimal totalPurchasePrice
) {
}
