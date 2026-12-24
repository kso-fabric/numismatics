package cz.kso.fabric.numismatics.services;

import cz.kso.fabric.common.exceptions.NotFoundException;
import cz.kso.fabric.numismatics.api.model.CreatePeriodRequest;
import cz.kso.fabric.numismatics.api.model.PeriodDTO;
import cz.kso.fabric.numismatics.api.model.PeriodListDTO;
import cz.kso.fabric.numismatics.api.model.PeriodSort;
import cz.kso.fabric.numismatics.api.model.UpdatePeriodRequest;
import cz.kso.fabric.numismatics.mappers.PeriodMapper;
import cz.kso.fabric.numismatics.repositories.PeriodRepository;
import cz.kso.fabric.numismatics.services.filters.PeriodFilter;
import cz.kso.fabric.numismatics.services.filters.PeriodSpecification;
import cz.kso.fabric.numismatics.utils.FilterUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PeriodService {

    private final PeriodRepository periodRepository;

    public PeriodListDTO listPeriods(PeriodFilter filter) {
        log.info("List periods => {}", filter);

        // TODO authorization

        var pageable = PageRequest.of(filter.page(), filter.limit());

        var sort = FilterUtils.createSort(filter.sort(), filter.order(), PeriodSort.ORDER);
        var specification = PeriodSpecification.from(filter)
                .and(FilterUtils.sortBy(sort));

        var periods = periodRepository.findAll(specification, pageable);

        var resp = new PeriodListDTO();
        resp.setTotal(periods.getTotalElements());
        resp.setTotalPages((long) periods.getTotalPages());
        resp.setLimit(filter.limit());
        resp.setPage(filter.page());

        for (var period : periods) {
            resp.addItemsItem(PeriodMapper.toDto(period));
        }

        return resp;
    }

    public PeriodDTO getPeriod(UUID id) {
        log.info("Getting period: {}", id);

        // TODO authorization

        var period = periodRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Period", id));

        return PeriodMapper.toDto(period);
    }

    public PeriodDTO createPeriod(CreatePeriodRequest request) {
        log.info("Creating new period");

        // TODO authorization

        // TODO validation (name etc...)
        var entity = PeriodMapper.toEntity(request);
        entity = periodRepository.save(entity);
        return PeriodMapper.toDto(entity);
    }

    @Transactional
    public void deletePeriod(UUID id) {
        log.info("Deleting period: {}", id);

        // TODO authorization

        var period = periodRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Period", id));

        periodRepository.delete(period);
    }

    @Transactional
    public PeriodDTO updatePeriod(UUID id, UpdatePeriodRequest request) {
        log.info("Updating period: {} => {}", id, request);

        // TODO authorization

        var entity = periodRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Period", id));

        PeriodMapper.update(request, entity);

        return PeriodMapper.toDto(entity);
    }
}
