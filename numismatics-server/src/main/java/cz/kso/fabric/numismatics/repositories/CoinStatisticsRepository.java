package cz.kso.fabric.numismatics.repositories;

import cz.kso.fabric.numismatics.entities.CoinEntity;
import cz.kso.fabric.numismatics.repositories.enums.CoinGroupBy;
import cz.kso.fabric.numismatics.repositories.projections.CoinGroupStatisticsPage;
import cz.kso.fabric.numismatics.repositories.projections.CollectionSummaryResult;
import cz.kso.fabric.numismatics.repositories.projections.RulerStatisticsResult;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

public interface CoinStatisticsRepository {

    CoinGroupStatisticsPage getGroupedStatistics(Specification<CoinEntity> specification,
                                                 Pageable pageable,
                                                 CoinGroupBy groupBy);

    Page<RulerStatisticsResult> getRulerStatistics(Specification<CoinEntity> specification,
                                                   Pageable pageable);

    CollectionSummaryResult getSummaryStatistics(Specification<CoinEntity> specification);
}
