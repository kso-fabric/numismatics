package cz.kso.fabric.numismatics.mappers;

import cz.kso.fabric.numismatics.api.model.CreatePeriodRequest;
import cz.kso.fabric.numismatics.api.model.PeriodDTO;
import cz.kso.fabric.numismatics.entities.PeriodEntity;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

public interface PeriodMapper {

    static PeriodDTO toDto(PeriodEntity entity) {
        return new PeriodDTO(entity.getId(),
                             entity.getName(),
                             entity.getShortName(),
                             entity.getDefaultMint(),
                             entity.getDefaultMetal(),
                             entity.getDefaultRulerId(),
                             entity.getDefaultNominal(),
                             entity.getOrder(),
                             entity.getCreatedAt().atOffset(ZoneOffset.UTC),
                             entity.getUpdatedAt().atOffset(ZoneOffset.UTC));
    }

    static PeriodEntity toEntity(CreatePeriodRequest request) {
        var entity = new PeriodEntity();
        entity.setName(request.getName());
        entity.setShortName(request.getShortName());
        entity.setDefaultMint(request.getDefaultMint());
        entity.setDefaultMetal(request.getDefaultMetal());
        entity.setDefaultNominal(request.getDefaultNominal());
        entity.setOrder(request.getOrder());
        return entity;
    }
}
