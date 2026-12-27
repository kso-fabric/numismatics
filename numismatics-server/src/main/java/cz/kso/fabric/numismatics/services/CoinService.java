package cz.kso.fabric.numismatics.services;

import cz.kso.fabric.common.exceptions.NotFoundException;
import cz.kso.fabric.numismatics.api.model.CoinDTO;
import cz.kso.fabric.numismatics.api.model.CoinListDTO;
import cz.kso.fabric.numismatics.api.model.CreateCoinRequest;
import cz.kso.fabric.numismatics.api.model.UpdateCoinRequest;
import cz.kso.fabric.numismatics.mappers.CoinMapper;
import cz.kso.fabric.numismatics.repositories.CoinRepository;
import cz.kso.fabric.numismatics.repositories.PeriodRepository;
import cz.kso.fabric.numismatics.repositories.RulerRepository;
import cz.kso.fabric.numismatics.services.filters.CoinFilter;
import cz.kso.fabric.numismatics.services.filters.CoinSpecification;
import cz.kso.fabric.storage.client.FileApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
public class CoinService {

    private final CoinRepository coinRepository;
    private final PeriodRepository periodRepository;
    private final RulerRepository rulerRepository;
    private final MediaService mediaService;
    private final FileApi fileApi;

    @Transactional(readOnly = true)
    public CoinListDTO listCoins(CoinFilter filter) {
        log.info("List coins => {}", filter);

        // TODO authorization

        var pageable = PageRequest.of(filter.page(), filter.limit());

        var coins = coinRepository.findAll(CoinSpecification.sorted(filter), pageable);

        var resp = new CoinListDTO();
        resp.setTotal(coins.getTotalElements());
        resp.setTotalPages((long) coins.getTotalPages());
        resp.setLimit(filter.limit());
        resp.setPage(filter.page());

        for (var coin : coins) {
            resp.addItemsItem(CoinMapper.toDto(coin));
        }

        return resp;
    }

    @Transactional(readOnly = true)
    public CoinDTO getCoin(UUID id) {
        log.info("Getting coin: {}", id);

        // TODO authorization

        var coin = coinRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Coin", id));

        return CoinMapper.toDto(coin);
    }

    @Transactional
    public CoinDTO createCoin(CreateCoinRequest request) {
        log.info("Creating new coin");

        // TODO authorization

        var entity = CoinMapper.toEntity(request, periodRepository, rulerRepository);
        entity = coinRepository.saveAndFlush(entity);
        return CoinMapper.toDto(entity);
    }

    @Transactional
    public void deleteCoin(UUID id) {
        log.info("Deleting coin: {}", id);

        // TODO authorization

        var entity = coinRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Coin", id));

        mediaService.deleteDirectory(entity);
        coinRepository.delete(entity);
    }

    @Transactional
    public CoinDTO updateCoin(UUID id, UpdateCoinRequest request) {
        log.info("Updating coin: {} => {}", id, request);

        // TODO authorization

        var entity = coinRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Coin", id));

        CoinMapper.update(request, entity, periodRepository, rulerRepository);

        return CoinMapper.toDto(entity);
    }

    @Transactional
    public void deleteMintMark(UUID id) {
        log.info("Deleting mint mark: {}", id);

        // TODO authorization

        var entity = coinRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Coin", id));

        if (entity.getMintMarkFileId() == null) {
            log.info("Mint mark already deleted: {}", id);
            return;
        }

        fileApi.deleteFile(entity.getMintMarkFileId());
        entity.setMintMarkFileId(null);
        coinRepository.save(entity);
    }

    @Transactional
    public void deleteCoinPhoto(UUID id) {
        log.info("Deleting coin photo: {}", id);

        // TODO authorization

        var entity = coinRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Coin", id));

        if (entity.getPhotoFileId() == null) {
            log.info("Coin photo already deleted: {}", id);
            return;
        }

        fileApi.deleteFile(entity.getPhotoFileId());
        entity.setPhotoFileId(null);
        coinRepository.save(entity);
    }

    @Transactional
    public CoinDTO uploadMintMark(UUID id,
                                  Resource body,
                                  String contentHash,
                                  String contentType) throws IOException, NoSuchAlgorithmException {
        log.info("Uploading mint mark: {} - {} - {} - {}", id, contentType, contentHash, body.contentLength());

        // TODO authorization

        var entity = coinRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Coin", id));

        var fileId = mediaService.uploadPhoto(entity,
                                              entity.getMintMarkFileId(),
                                              body,
                                              contentHash,
                                              contentType,
                                              "mintMark");
        entity.setMintMarkFileId(fileId);
        return CoinMapper.toDto(entity);
    }

    @Transactional
    public CoinDTO uploadCoinPhoto(UUID id,
                                   Resource body,
                                   String contentHash,
                                   String contentType) throws IOException, NoSuchAlgorithmException {
        log.info("Uploading coin photo: {} - {} - {} - {}", id, contentType, contentHash, body.contentLength());

        // TODO authorization

        var entity = coinRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Coin", id));

        var fileId = mediaService.uploadPhoto(entity,
                                              entity.getPhotoFileId(),
                                              body,
                                              contentHash,
                                              contentType,
                                              "coinPhoto");
        entity.setPhotoFileId(fileId);
        return CoinMapper.toDto(entity);
    }

}
