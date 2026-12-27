package cz.kso.fabric.numismatics.mappers;

import cz.kso.fabric.numismatics.api.model.CreateRulerRequest;
import cz.kso.fabric.numismatics.api.model.RulerDTO;
import cz.kso.fabric.numismatics.api.model.UpdateRulerRequest;
import cz.kso.fabric.numismatics.entities.PeriodEntity;
import cz.kso.fabric.numismatics.entities.RulerEntity;
import cz.kso.fabric.numismatics.repositories.PeriodRepository;
import cz.kso.fabric.numismatics.utils.MapperUtils;

import java.time.ZoneOffset;
import java.util.stream.Collectors;

public interface RulerMapper {

    static RulerDTO toDto(RulerEntity entity) {
        return new RulerDTO(entity.getId(),
                            entity.getPeriods().stream()
                                    .map(PeriodEntity::getId)
                                    .collect(Collectors.toSet()),
                            entity.getName(),
                            entity.getLifeSpan(),
                            entity.getReign(),
                            entity.getMonetaryReform(),
                            entity.getPortraitFileId(),
                            entity.getCreatedAt().atOffset(ZoneOffset.UTC),
                            entity.getUpdatedAt().atOffset(ZoneOffset.UTC));
    }

    static RulerEntity toEntity(CreateRulerRequest request,
                                PeriodRepository periodRepository) {
        var entity = new RulerEntity();
        entity.setName(request.getName());
        entity.setLifeSpan(request.getLifeSpan());
        entity.setReign(request.getReign());
        entity.setMonetaryReform(request.getMonetaryReform());
        entity.setPeriods(MapperUtils.findAllRequiredById(request.getPeriodIds(),
                                                          periodRepository,
                                                          "Periods"));
        return entity;
    }

    static void update(UpdateRulerRequest request,
                       RulerEntity entity,
                       PeriodRepository periodRepository) {
        MapperUtils.applyIfPresent(request.getName(), entity::setName);
        MapperUtils.applyIfPresent(request.getLifeSpan(), entity::setLifeSpan);
        MapperUtils.applyIfPresent(request.getReign(), entity::setReign);
        MapperUtils.applyIfPresent(request.getMonetaryReform(), entity::setMonetaryReform);
        MapperUtils.applyIfPresentIds(request.getPeriodIds(),
                                      periodRepository,
                                      entity::setPeriods,
                                      "Periods");
    }
}
