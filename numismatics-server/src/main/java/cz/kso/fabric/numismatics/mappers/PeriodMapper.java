package cz.kso.fabric.numismatics.mappers;

import cz.kso.fabric.numismatics.api.model.PeriodDTO;
import cz.kso.fabric.numismatics.entities.PeriodEntity;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

public interface PeriodMapper {

    DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    static PeriodDTO toDto(PeriodEntity entity) {
        return new PeriodDTO(entity.getId(),
                             entity.getName(),
                             entity.getShortName(),
                             entity.getDefaultMint(),
                             entity.getDefaultMetal(),
                             entity.getDefaultRulerId(),
                             entity.getDefaultNominal(),
                             entity.getOrder(),
                             entity.getLegacyKey(),
                             entity.getCreatedAt().atOffset(ZoneOffset.UTC),
                             entity.getUpdatedAt().atOffset(ZoneOffset.UTC));
    }
}
