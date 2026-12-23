package cz.kso.fabric.numismatics.services;

import cz.kso.fabric.common.exceptions.NotFoundException;
import cz.kso.fabric.numismatics.api.model.CoinDTO;
import cz.kso.fabric.numismatics.api.model.CoinListDTO;
import cz.kso.fabric.numismatics.api.model.CoinSort;
import cz.kso.fabric.numismatics.api.model.CreateCoinRequest;
import cz.kso.fabric.numismatics.api.model.UpdateCoinRequest;
import cz.kso.fabric.numismatics.config.StorageConfiguration;
import cz.kso.fabric.numismatics.mappers.CoinMapper;
import cz.kso.fabric.numismatics.repositories.CoinRepository;
import cz.kso.fabric.numismatics.repositories.PeriodRepository;
import cz.kso.fabric.numismatics.repositories.RulerRepository;
import cz.kso.fabric.numismatics.services.filters.CoinFilter;
import cz.kso.fabric.numismatics.services.filters.CoinSpecification;
import cz.kso.fabric.numismatics.utils.FilterUtils;
import cz.kso.fabric.storage.client.DirectoryApi;
import cz.kso.fabric.storage.client.FileApi;
import cz.kso.fabric.storage.client.ItemApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CoinService {

    private final CoinRepository coinRepository;
    private final PeriodRepository periodRepository;
    private final RulerRepository rulerRepository;
    private final ItemApi itemApi;
    private final FileApi fileApi;
    private final DirectoryApi directoryApi;
    private final StorageConfiguration storageConfiguration;

    @Transactional(readOnly = true)
    public CoinListDTO listCoins(CoinFilter filter) {
        log.info("List coins => {}", filter);

        // TODO authorization

        // TODO validate filter

        var pageable = PageRequest.of(
                filter.page(),
                filter.limit(),
                FilterUtils.createSort(filter.sort(),
                                       filter.order(),
                                       CoinSort.UPDATED_AT)
        );

        var coins = coinRepository.findAll(CoinSpecification.from(filter), pageable);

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

    public CoinDTO createCoin(CreateCoinRequest request) {
        log.info("Creating new coin");

        // TODO authorization

        // TODO validation
        var entity = CoinMapper.toEntity(request);
        entity = coinRepository.save(entity);
        return CoinMapper.toDto(entity);
    }

    @Transactional
    public void deleteCoin(UUID id) {
        log.info("Deleting coin: {}", id);

        // TODO authorization

        var entity = coinRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Coin", id));

        if (entity.getPhotoFileId() != null) {
            log.info("Deleting photo: {} - {}", id, entity.getPhotoFileId());
            fileApi.deleteFile(entity.getPhotoFileId());
        }

        if (entity.getMintMarkFileId() != null) {
            log.info("Deleting mint mark: {} - {}", id, entity.getMintMarkFileId());
            fileApi.deleteFile(entity.getMintMarkFileId());
        }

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

    public Resource getMintMark(UUID id) {
        log.info("Getting mint mark: {}", id);

        // TODO authorization

        var entity = coinRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Coin", id));

        if (entity.getMintMarkFileId() == null) {
            throw new NotFoundException("Coin %s does not have mint mark", id);
        }

        // TODO streaming
        var file = fileApi.downloadFile(entity.getMintMarkFileId());
        return new FileSystemResource(file);
    }

    public Resource getCoinPhoto(UUID id) {
        log.info("Getting coin photo: {}", id);

        // TODO authorization

        var entity = coinRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Coin", id));

        if (entity.getPhotoFileId() == null) {
            throw new NotFoundException("Coin %s does not have photo", id);
        }

        // TODO streaming
        var file = fileApi.downloadFile(entity.getPhotoFileId());
        return new FileSystemResource(file);
    }

    @Transactional
    public void deleteMintMark(UUID id) {
        log.info("Deleting mint mark: {}", id);

        // TODO authorization

        var entity = coinRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Coin", id));

        if (entity.getMintMarkFileId() == null) {
            throw new NotFoundException("Coin %s does not have mint mark", id);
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
            throw new NotFoundException("Coin %s does not have photo", id);
        }

        fileApi.deleteFile(entity.getPhotoFileId());
        entity.setPhotoFileId(null);
        coinRepository.save(entity);
    }

    public void uploadMintMark(UUID id, Resource body, String fileName) throws IOException {
        log.info("Uploading mint mark: {} - {}", id, fileName);

        // TODO authorization

        var entity = coinRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Coin", id));


        if (entity.getMintMarkFileId() == null) {
//            fileApi.uploadFile(fileName,
//                               body.getFile(),
//                               storageConfiguration.getDirectoryId(),
//                               )
        }
    }

}
