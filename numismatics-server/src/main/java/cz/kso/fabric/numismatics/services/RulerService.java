package cz.kso.fabric.numismatics.services;

import cz.kso.fabric.common.exceptions.NotFoundException;
import cz.kso.fabric.numismatics.api.model.CreateRulerRequest;
import cz.kso.fabric.numismatics.api.model.PeriodListDTO;
import cz.kso.fabric.numismatics.api.model.PeriodSort;
import cz.kso.fabric.numismatics.api.model.RulerDTO;
import cz.kso.fabric.numismatics.api.model.RulerListDTO;
import cz.kso.fabric.numismatics.api.model.RulerSort;
import cz.kso.fabric.numismatics.api.model.UpdateCoinRequest;
import cz.kso.fabric.numismatics.api.model.UpdateRulerRequest;
import cz.kso.fabric.numismatics.mappers.PeriodMapper;
import cz.kso.fabric.numismatics.mappers.RulerMapper;
import cz.kso.fabric.numismatics.repositories.PeriodRepository;
import cz.kso.fabric.numismatics.repositories.RulerRepository;
import cz.kso.fabric.numismatics.services.filters.PeriodFilter;
import cz.kso.fabric.numismatics.services.filters.PeriodSpecification;
import cz.kso.fabric.numismatics.services.filters.RulerFilter;
import cz.kso.fabric.numismatics.services.filters.RulerSpecification;
import cz.kso.fabric.numismatics.utils.FilterUtils;
import cz.kso.fabric.storage.client.FileApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class RulerService {

    private final RulerRepository rulerRepository;
    private final PeriodRepository periodRepository;
    private final MediaService mediaService;
    private final FileApi fileApi;

    @Transactional(readOnly = true)
    public RulerListDTO listRulers(RulerFilter filter) {
        log.info("List rulers => {}", filter);

        // TODO authorization

        // TODO validate filter

        var pageable = PageRequest.of(
                filter.page(),
                filter.limit(),
                FilterUtils.createSort(filter.sort(),
                                       filter.order(),
                                       RulerSort.NAME)
        );

        var periods = rulerRepository.findAll(RulerSpecification.from(filter), pageable);

        var resp = new RulerListDTO();
        resp.setTotal(periods.getTotalElements());
        resp.setTotalPages((long) periods.getTotalPages());
        resp.setLimit(filter.limit());
        resp.setPage(filter.page());

        for (var period : periods) {
            resp.addItemsItem(RulerMapper.toDto(period));
        }

        return resp;
    }

    @Transactional(readOnly = true)
    public RulerDTO getRuler(UUID id) {
        log.info("Getting ruler: {}", id);

        // TODO authorization

        var ruler = rulerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Ruler", id));

        return RulerMapper.toDto(ruler);
    }

    @Transactional
    public RulerDTO createRuler(CreateRulerRequest request) {
        log.info("Creating new ruler");

        // TODO auhtorization

        // TODO validation
        var entity = RulerMapper.toEntity(request, periodRepository);
        entity = rulerRepository.save(entity);
        return RulerMapper.toDto(entity);
    }

    @Transactional
    public void deleteRuler(UUID id) {
        log.info("Deleting ruler: {}", id);

        // TODO authorization

        var entity = rulerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Ruler", id));

        mediaService.deleteDirectory(entity);
        rulerRepository.delete(entity);
    }

    @Transactional
    public RulerDTO updateRuler(UUID id, UpdateRulerRequest request) {
        log.info("Updating ruler: {} => {}", id, request);

        // TODO authorization

        var entity = rulerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Ruler", id));

        RulerMapper.update(request, entity, periodRepository);

        return RulerMapper.toDto(entity);
    }

    public Resource getRulerPortrait(UUID id) {
        log.info("Getting ruler portrait: {}", id);

        // TODO authorization

        var entity = rulerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Ruler", id));

        if (entity.getPortraitFileId() == null) {
            throw new NotFoundException("Ruler %s does not have portrait", id);
        }

        // TODO streaming
        var file = fileApi.downloadFile(entity.getPortraitFileId());
        return new FileSystemResource(file);
    }

    public void deleteRulerPortrait(UUID id) {
        log.info("Deleting ruler portrait: {}", id);

        // TODO authorization

        var entity = rulerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Ruler", id));

        if (entity.getPortraitFileId() == null) {
            throw new NotFoundException("Ruler %s does not have portrait", id);
        }

        fileApi.deleteFile(entity.getPortraitFileId());
        entity.setPortraitFileId(null);
        rulerRepository.save(entity);
    }

    @Transactional
    public RulerDTO uploadRulerPortrait(UUID id,
                                        Resource body,
                                        String contentHash,
                                        String contentType) throws IOException, NoSuchAlgorithmException {
        log.info("Uploading ruler portrait: {} - {} - {} - {}", id, contentType, contentHash, body.contentLength());

        // TODO authorization

        var entity = rulerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Ruler", id));

        var fileId = mediaService.uploadPhoto(entity,
                                              entity.getPortraitFileId(),
                                              body,
                                              contentHash,
                                              contentType,
                                              "portrait");
        entity.setPortraitFileId(fileId);
        return RulerMapper.toDto(entity);
    }
}
