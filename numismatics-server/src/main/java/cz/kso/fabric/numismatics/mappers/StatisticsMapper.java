package cz.kso.fabric.numismatics.mappers;

import cz.kso.fabric.numismatics.api.model.CollectionSummaryDTO;
import cz.kso.fabric.numismatics.api.model.MetalStatisticsDTO;
import cz.kso.fabric.numismatics.api.model.MintStatisticsDTO;
import cz.kso.fabric.numismatics.api.model.RulerStatisticsDTO;
import cz.kso.fabric.numismatics.repositories.projections.CoinGroupStatisticsResult;
import cz.kso.fabric.numismatics.repositories.projections.CollectionSummaryResult;
import cz.kso.fabric.numismatics.repositories.projections.RulerStatisticsResult;

import java.math.BigDecimal;
import java.math.RoundingMode;

public interface StatisticsMapper {

    static MetalStatisticsDTO toMetalDto(CoinGroupStatisticsResult entity) {
        return new MetalStatisticsDTO()
                .metal(entity.label())
                .recordCount(entity.recordCount())
                .coinCount(entity.coinCount())
                .pricedRecordCount(entity.pricedRecordCount())
                .totalPurchasePrice(entity.totalPurchasePrice());
    }

    static MintStatisticsDTO toMintDto(CoinGroupStatisticsResult entity, long totalCoinCount) {
        return new MintStatisticsDTO()
                .mint(entity.label())
                .recordCount(entity.recordCount())
                .coinCount(entity.coinCount())
                .pricedRecordCount(entity.pricedRecordCount())
                .totalPurchasePrice(entity.totalPurchasePrice())
                .sharePercent(calcSharePercent(entity.coinCount(), totalCoinCount));
    }

    static RulerStatisticsDTO toRulerDto(RulerStatisticsResult entity) {
        return new RulerStatisticsDTO()
                .rulerId(entity.rulerId())
                .rulerName(entity.rulerName())
                .recordCount(entity.recordCount())
                .coinCount(entity.coinCount())
                .pricedRecordCount(entity.pricedRecordCount())
                .totalPurchasePrice(entity.totalPurchasePrice())
                .averagePurchasePrice(calcAveragePurchasePrice(entity.totalPurchasePrice(),
                                                               entity.pricedRecordCount()));

    }

    static CollectionSummaryDTO toSummaryDto(CollectionSummaryResult entity) {
        return new CollectionSummaryDTO()
                .recordCount(entity.recordCount())
                .coinCount(entity.coinCount())
                .pricedRecordCount(entity.pricedRecordCount())
                .rulerCount(entity.rulerCount())
                .mintCount(entity.mintCount())
                .coinPhotoCount(entity.coinPhotoCount())
                .rulerPortraitCount(entity.rulerPortraitCount())
                .mintMarkPhotoCount(entity.mintMarkPhotoCount())
                .totalPurchasePrice(entity.totalPurchasePrice());
    }

    private static BigDecimal calcSharePercent(long coinCount, long totalCoinCount) {
        return totalCoinCount == 0 ? BigDecimal.ZERO :
                BigDecimal.valueOf(coinCount)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(totalCoinCount),
                                2,
                                RoundingMode.HALF_UP);
    }

    private static BigDecimal calcAveragePurchasePrice(BigDecimal totalPurchasePrice,
                                                       long pricedRecordCount) {
        return pricedRecordCount == 0 ? null
                : totalPurchasePrice.divide(
                        BigDecimal.valueOf(pricedRecordCount),
                        2,
                        RoundingMode.HALF_UP);
    }
}
