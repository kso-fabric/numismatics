package cz.kso.fabric.numismatics.services;

import cz.kso.fabric.numismatics.api.model.PeriodListDTO;
import cz.kso.fabric.numismatics.services.filters.PeriodFilter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PeriodService {

    public PeriodListDTO listPeriods(PeriodFilter filter) {
        log.info("Listing periods => {}", filter);

        return new PeriodListDTO();
    }
}
