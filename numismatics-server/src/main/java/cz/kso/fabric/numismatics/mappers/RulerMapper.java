package cz.kso.fabric.numismatics.mappers;

import cz.kso.fabric.numismatics.api.model.RulerDTO;
import cz.kso.fabric.numismatics.entities.PeriodEntity;
import cz.kso.fabric.numismatics.entities.RulerEntity;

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
}
