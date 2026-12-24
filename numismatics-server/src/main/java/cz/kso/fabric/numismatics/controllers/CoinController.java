package cz.kso.fabric.numismatics.controllers;

import cz.kso.fabric.numismatics.api.CoinApi;
import cz.kso.fabric.numismatics.api.model.CoinDTO;
import cz.kso.fabric.numismatics.api.model.CoinListDTO;
import cz.kso.fabric.numismatics.api.model.CoinSort;
import cz.kso.fabric.numismatics.api.model.CreateCoinRequest;
import cz.kso.fabric.numismatics.api.model.SortOrder;
import cz.kso.fabric.numismatics.api.model.UpdateCoinRequest;
import cz.kso.fabric.numismatics.services.CoinService;
import cz.kso.fabric.numismatics.services.filters.CoinFilter;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

@RestController
public class CoinController implements CoinApi {

    private final CoinService coinService;

    public CoinController(CoinService coinService) {
        this.coinService = coinService;
    }

    @Override
    public ResponseEntity<CoinDTO> createCoin(CreateCoinRequest createCoinRequest) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(coinService.createCoin(createCoinRequest));
    }

    @Override
    public ResponseEntity<Void> deleteCoin(UUID id) {
        coinService.deleteCoin(id);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<Void> deleteCoinMintMark(UUID id) {
        coinService.deleteMintMark(id);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<Void> deleteCoinPhoto(UUID id) {
        coinService.deleteCoinPhoto(id);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<CoinDTO> getCoin(UUID id) {
        return ResponseEntity.ok(coinService.getCoin(id));
    }

    @Override
    public ResponseEntity<Resource> getCoinMintMark(UUID id) {
        return ResponseEntity.ok(coinService.getMintMark(id));
    }

    @Override
    public ResponseEntity<Resource> getCoinPhoto(UUID id) {
        return ResponseEntity.ok(coinService.getCoinPhoto(id));
    }

    @Override
    public ResponseEntity<CoinListDTO> listCoins(@Nullable Set<UUID> periodIds,
                                                 @Nullable Set<UUID> rulerIds,
                                                 @Nullable String mint,
                                                 @Nullable String metal,
                                                 @Nullable Boolean hasPrice,
                                                 @Nullable Boolean hasPhoto,
                                                 @Nullable String denomination,
                                                 @Nullable String fraction,
                                                 @Nullable String mintYear,
                                                 @Nullable String rulerName,
                                                 @Nullable String mintMaster,
                                                 @Nullable String mintMark,
                                                 @Nullable String catalogReference,
                                                 @Nullable String condition,
                                                 @Nullable String prescribedFineness,
                                                 @Nullable String purchaseSource,
                                                 @Nullable String notes,
                                                 @Nullable String defectDescription,
                                                 @Nullable Boolean hasMintMarkPhoto,
                                                 @Nullable BigDecimal minPurchasePrice,
                                                 @Nullable BigDecimal maxPurchasePrice,
                                                 @Nullable Long minQuantity,
                                                 @Nullable Long maxQuantity,
                                                 @Nullable BigDecimal minWeight,
                                                 @Nullable BigDecimal maxWeight,
                                                 @Nullable BigDecimal minAverageWeight,
                                                 @Nullable BigDecimal maxAverageWeight,
                                                 @Nullable BigDecimal minDiameter,
                                                 @Nullable BigDecimal maxDiameter,
                                                 @Nullable BigDecimal minAverageDiameter,
                                                 @Nullable BigDecimal maxAverageDiameter,
                                                 @Nullable String search,
                                                 @Nullable OffsetDateTime createdFrom,
                                                 @Nullable OffsetDateTime createdTo,
                                                 @Nullable OffsetDateTime updatedFrom,
                                                 @Nullable OffsetDateTime updatedTo,
                                                 CoinSort sort,
                                                 SortOrder order,
                                                 Integer limit,
                                                 Integer page) {
        return ResponseEntity.ok(coinService.listCoins(new CoinFilter(
                periodIds,
                rulerIds,
                mint,
                metal,
                hasPrice,
                hasPhoto,
                denomination,
                fraction,
                mintYear,
                rulerName,
                mintMaster,
                mintMark,
                catalogReference,
                condition,
                prescribedFineness,
                purchaseSource,
                notes,
                defectDescription,
                hasMintMarkPhoto,
                minPurchasePrice,
                maxPurchasePrice,
                minQuantity,
                maxQuantity,
                minWeight,
                maxWeight,
                minAverageWeight,
                maxAverageWeight,
                minDiameter,
                maxDiameter,
                minAverageDiameter,
                maxAverageDiameter,
                search,
                createdFrom,
                createdTo,
                updatedFrom,
                updatedTo,
                sort,
                order,
                limit,
                page
        )));
    }

    @Override
    public ResponseEntity<CoinDTO> putCoinMintMark(String xContentType,
                                                   UUID id,
                                                   Resource body,
                                                   @Nullable String xContentSHA256) {
        try {
            return ResponseEntity.ok(coinService.uploadMintMark(id,
                                                                body,
                                                                xContentSHA256,
                                                                xContentType));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public ResponseEntity<CoinDTO> putCoinPhoto(String xContentType,
                                                UUID id,
                                                Resource body,
                                                @Nullable String xContentSHA256) {
        try {
            return ResponseEntity.ok(coinService.uploadCoinPhoto(id,
                                                                 body,
                                                                 xContentSHA256,
                                                                 xContentType));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public ResponseEntity<CoinDTO> updateCoin(UUID id, UpdateCoinRequest updateCoinRequest) {
        return ResponseEntity.ok(coinService.updateCoin(id, updateCoinRequest));
    }
}
