package cz.kso.fabric.numismatics.services.filters;

import cz.kso.fabric.numismatics.api.model.CreatePeriodRequest;
import cz.kso.fabric.numismatics.api.model.PeriodDTO;
import cz.kso.fabric.numismatics.api.model.PeriodListDTO;
import cz.kso.fabric.numismatics.api.model.PeriodSort;
import cz.kso.fabric.numismatics.api.model.SortOrder;
import cz.kso.fabric.numismatics.entities.PeriodEntity;
import cz.kso.fabric.numismatics.exceptions.NotFoundException;
import cz.kso.fabric.numismatics.mappers.PeriodMapper;
import cz.kso.fabric.numismatics.repositories.PeriodRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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

        // TODO validate filter

        var pageable = PageRequest.of(
                filter.page(),
                filter.limit(),
                createSort(filter)
        );

        var periods = periodRepository.findAll(PeriodSpecification.from(filter), pageable);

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

        var entity = new PeriodEntity();
        entity.setName(request.getName());
        entity.setShortName(request.getShortName());
        entity.setDefaultMint(request.getDefaultMint());
        entity.setDefaultMetal(request.getDefaultMetal());
        entity.setDefaultNominal(request.getDefaultNominal());
        entity.setOrder(request.getOrder());
        entity.setLegacyKey(request.getLegacyKey());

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

    private Sort createSort(PeriodFilter filter) {
        var sort = filter.sort() == null
                ? PeriodSort.NAME
                : filter.sort();

        var direction = filter.order() == SortOrder.DESC
                ? Sort.Direction.DESC
                : Sort.Direction.ASC;

        var property = switch (sort) {
            case NAME -> "name";
            case ORDER -> "order";
            case SHORT_NAME -> "shortName";
            case CREATED_AT -> "createdAt";
            case UPDATED_AT -> "updatedAt";
        };

        return Sort.by(
                new Sort.Order(direction, property),
                Sort.Order.asc("id")
        );
    }
}
