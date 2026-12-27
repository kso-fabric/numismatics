package cz.kso.fabric.numismatics.mappers;

import cz.kso.fabric.numismatics.api.model.CreatePeriodRequest;
import cz.kso.fabric.numismatics.api.model.PeriodDTO;
import cz.kso.fabric.numismatics.api.model.UpdatePeriodRequest;
import cz.kso.fabric.numismatics.entities.PeriodEntity;
import cz.kso.fabric.numismatics.utils.MapperUtils;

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

    static void update(UpdatePeriodRequest request, PeriodEntity entity) {
        MapperUtils.applyIfPresent(request.getName(), entity::setName);
        MapperUtils.applyIfPresent(request.getShortName(), entity::setShortName);
        MapperUtils.applyIfPresent(request.getDefaultMint(), entity::setDefaultMint);
        MapperUtils.applyIfPresent(request.getDefaultMetal(), entity::setDefaultMetal);
        MapperUtils.applyIfPresent(request.getDefaultRuler(), entity::setDefaultRulerId);
        MapperUtils.applyIfPresent(request.getDefaultNominal(), entity::setDefaultNominal);
        MapperUtils.applyIfPresent(request.getOrder(), entity::setOrder);
    }
}
