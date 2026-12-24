package cz.kso.fabric.numismatics.services;

import cz.kso.fabric.numismatics.api.model.CollectionSummaryDTO;
import cz.kso.fabric.numismatics.api.model.MetalStatisticsListDTO;
import cz.kso.fabric.numismatics.api.model.MintStatisticsListDTO;
import cz.kso.fabric.numismatics.api.model.RulerStatisticsListDTO;
import cz.kso.fabric.numismatics.mappers.StatisticsMapper;
import cz.kso.fabric.numismatics.repositories.CoinRepository;
import cz.kso.fabric.numismatics.repositories.enums.CoinGroupBy;
import cz.kso.fabric.numismatics.services.filters.CoinFilter;
import cz.kso.fabric.numismatics.services.filters.CoinSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class StatisticsService {

    private final CoinRepository coinRepository;

    @Transactional(readOnly = true)
    public MetalStatisticsListDTO getMetalStatistics(CoinFilter filter) {
        log.info("Getting metal statistics => {}", filter);

        // TODO authorization

        // TODO validate filter

        var pageable = PageRequest.of(filter.page(), filter.limit());
        var result = coinRepository.getGroupedStatistics(CoinSpecification.from(filter),
                                                         pageable,
                                                         CoinGroupBy.METAL);
        var page = result.page();

        var resp = new MetalStatisticsListDTO();
        resp.setTotal(page.getTotalElements());
        resp.setTotalPages((long) page.getTotalPages());
        resp.setPage(filter.page());
        resp.setLimit(filter.limit());

        for (var res : page) {
            resp.addItemsItem(StatisticsMapper.toMetalDto(res));
        }

        return resp;
    }

    @Transactional(readOnly = true)
    public MintStatisticsListDTO getMintStatistics(CoinFilter filter) {
        log.info("Getting mint statistics => {}", filter);

        // TODO authorization

        // TODO validate filter

        var pageable = PageRequest.of(filter.page(), filter.limit());
        var result = coinRepository.getGroupedStatistics(CoinSpecification.from(filter),
                                                         pageable,
                                                         CoinGroupBy.MINT);
        var page = result.page();

        var resp = new MintStatisticsListDTO();
        resp.setTotal(page.getTotalElements());
        resp.setTotalPages((long) page.getTotalPages());
        resp.setPage(filter.page());
        resp.setLimit(filter.limit());

        for (var res : page) {
            resp.addItemsItem(StatisticsMapper.toMintDto(res, result.totalCoinCount()));
        }

        return resp;
    }

    @Transactional(readOnly = true)
    public RulerStatisticsListDTO getRulerStatistics(CoinFilter filter) {
        log.info("Getting ruler statistics => {}", filter);

        // TODO authorization

        // TODO validate filter

        var pageable = PageRequest.of(filter.page(), filter.limit());
        var page = coinRepository.getRulerStatistics(CoinSpecification.from(filter),
                                                       pageable);

        var resp = new RulerStatisticsListDTO();
        resp.setTotal(page.getTotalElements());
        resp.setTotalPages((long) page.getTotalPages());
        resp.setPage(filter.page());
        resp.setLimit(filter.limit());

        for (var res : page) {
            resp.addItemsItem(StatisticsMapper.toRulerDto(res));
        }

        return resp;
    }

    @Transactional(readOnly = true)
    public CollectionSummaryDTO getSummary(CoinFilter filter) {
        log.info("Getting summary statistics => {}", filter);

        // TODO authorization

        // TODO validate filter

        var result = coinRepository.getSummaryStatistics(CoinSpecification.from(filter));
        return StatisticsMapper.toSummaryDto(result);
    }
}
