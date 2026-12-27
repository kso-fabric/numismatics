package cz.kso.fabric.numismatics.mappers;

import cz.kso.fabric.numismatics.api.model.CoinDTO;
import cz.kso.fabric.numismatics.api.model.CreateCoinRequest;
import cz.kso.fabric.numismatics.api.model.UpdateCoinRequest;
import cz.kso.fabric.numismatics.entities.CoinEntity;
import cz.kso.fabric.numismatics.entities.PeriodEntity;
import cz.kso.fabric.numismatics.entities.RulerEntity;
import cz.kso.fabric.numismatics.repositories.PeriodRepository;
import cz.kso.fabric.numismatics.repositories.RulerRepository;
import cz.kso.fabric.numismatics.utils.MapperUtils;

import java.time.ZoneOffset;
import java.util.stream.Collectors;

public interface CoinMapper {

    static CoinDTO toDto(CoinEntity entity) {
        return new CoinDTO(entity.getId(),
                           entity.getPeriods().stream()
                                   .map(PeriodEntity::getId)
                                   .collect(Collectors.toSet()),
                           entity.getRulers().stream()
                                   .map(RulerEntity::getId)
                                   .collect(Collectors.toSet()),
                           entity.getDenomination(),
                           entity.getFraction(),
                           entity.getMintYear(),
                           entity.getMint(),
                           entity.getMintMaster(),
                           entity.getMintMark(),
                           entity.getCatalogReference(),
                           entity.getCondition(),
                           entity.getDefectDescription(),
                           entity.getMetal(),
                           entity.getPrescribedFineness(),
                           entity.getWeight(),
                           entity.getAverageWeight(),
                           entity.getDiameter(),
                           entity.getAverageDiameter(),
                           entity.getPurchasePrice(),
                           entity.getPurchaseSource(),
                           entity.getQuantity(),
                           entity.getNotes(),
                           entity.getPhotoFileId(),
                           entity.getMintMarkFileId(),
                           entity.getCreatedAt().atOffset(ZoneOffset.UTC),
                           entity.getUpdatedAt().atOffset(ZoneOffset.UTC)
        );
    }

    static CoinEntity toEntity(CreateCoinRequest request,
                               PeriodRepository periodRepository,
                               RulerRepository rulerRepository) {
        var entity = new CoinEntity();
        entity.setDenomination(request.getDenomination());
        entity.setFraction(request.getFraction());
        entity.setMintYear(request.getMintYear());
        entity.setMint(request.getMint());
        entity.setMintMaster(request.getMintMaster());
        entity.setMintMark(request.getMintMark());
        entity.setCatalogReference(request.getCatalogReference());
        entity.setCondition(request.getCondition());
        entity.setDefectDescription(request.getDefectDescription());
        entity.setMetal(request.getMetal());
        entity.setPrescribedFineness(request.getPrescribedFineness());
        entity.setWeight(request.getWeight());
        entity.setAverageWeight(request.getAverageWeight());
        entity.setDiameter(request.getDiameter());
        entity.setAverageDiameter(request.getAverageDiameter());
        entity.setPurchasePrice(request.getPurchasePrice());
        entity.setPurchaseSource(request.getPurchaseSource());
        entity.setQuantity(request.getQuantity());
        entity.setNotes(request.getNotes());
        entity.setPeriods(MapperUtils.findAllRequiredById(request.getPeriodIds(),
                                                          periodRepository,
                                                          "Periods"));
        entity.setRulers(MapperUtils.findAllRequiredById(request.getRulerIds(),
                                                         rulerRepository,
                                                         "Rulers"));

        return entity;
    }

    static void update(UpdateCoinRequest request,
                       CoinEntity entity,
                       PeriodRepository periodRepository,
                       RulerRepository rulerRepository) {
        MapperUtils.applyRequiredIfPresent(request.getDenomination(), entity::setDenomination, "denomination");
        MapperUtils.applyRequiredIfPresent(request.getQuantity(), entity::setQuantity, "quantity");
        MapperUtils.applyRequiredIfPresent(request.getMetal(), entity::setMetal, "metal");
        MapperUtils.applyIfPresent(request.getFraction(), entity::setFraction);
        MapperUtils.applyIfPresent(request.getMintYear(), entity::setMintYear);
        MapperUtils.applyIfPresent(request.getMint(), entity::setMint);
        MapperUtils.applyIfPresent(request.getMintMaster(), entity::setMintMaster);
        MapperUtils.applyIfPresent(request.getMintMark(), entity::setMintMark);
        MapperUtils.applyIfPresent(request.getCatalogReference(), entity::setCatalogReference);
        MapperUtils.applyIfPresent(request.getCondition(), entity::setCondition);
        MapperUtils.applyIfPresent(request.getDefectDescription(), entity::setDefectDescription);
        MapperUtils.applyIfPresent(request.getPrescribedFineness(), entity::setPrescribedFineness);
        MapperUtils.applyIfPresent(request.getWeight(), entity::setWeight);
        MapperUtils.applyIfPresent(request.getAverageWeight(), entity::setAverageWeight);
        MapperUtils.applyIfPresent(request.getDiameter(), entity::setDiameter);
        MapperUtils.applyIfPresent(request.getAverageDiameter(), entity::setAverageDiameter);
        MapperUtils.applyIfPresent(request.getPurchasePrice(), entity::setPurchasePrice);
        MapperUtils.applyIfPresent(request.getPurchaseSource(), entity::setPurchaseSource);
        MapperUtils.applyIfPresent(request.getNotes(), entity::setNotes);
        MapperUtils.applyIfPresentIds(request.getPeriodIds(),
                                      periodRepository,
                                      entity::setPeriods,
                                      "Periods");
        MapperUtils.applyIfPresentIds(request.getRulerIds(),
                                      rulerRepository,
                                      entity::setRulers,
                                      "Rulers");
    }
}
