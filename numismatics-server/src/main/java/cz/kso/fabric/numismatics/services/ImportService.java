package cz.kso.fabric.numismatics.services;

import cz.kso.fabric.common.api.StorageDirectoryAware;
import cz.kso.fabric.common.exceptions.ConflictException;
import cz.kso.fabric.common.exceptions.ServiceUnavailableException;
import cz.kso.fabric.numismatics.api.model.CollectionBackupDTO;
import cz.kso.fabric.numismatics.api.model.ImportReportDTO;
import cz.kso.fabric.numismatics.repositories.ImportRepository;
import cz.kso.fabric.numismatics.services.imports.ImportValidator;
import cz.kso.fabric.numismatics.services.imports.ValidatedBackup;
import cz.kso.fabric.numismatics.utils.MapperUtils;
import cz.kso.fabric.storage.client.DirectoryApi;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientResponseException;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Service
@RequiredArgsConstructor
public class ImportService {

    private final ImportRepository importRepository;
    private final ImportValidator validator;
    private final MediaService mediaService;
    private final DirectoryApi directoryApi;
    private final PlatformTransactionManager transactionManager;

    // Do not annotate this method with @Transactional:
    // cleanup must happen AFTER the transaction has actually rolled back.
    public ImportReportDTO importCollection(Resource resource,
                                            Boolean dryRun) {
        var validateOnly = !Boolean.FALSE.equals(dryRun);

        log.info("Importing collection (dryRun={})", validateOnly);

        // TODO authorization

        var backup = validator.validate(request);

        if (validateOnly) {
            var warnings = new ArrayList<String>();

            if (!importRepository.isEmpty()) {
                warnings.add("Target collection is not empty");
            }

            return createReport(backup, true, warnings);
        }

        var stagedOwners = new ArrayList<ImportMediaOwner>();
        var completion = new AtomicInteger(TransactionSynchronization.STATUS_UNKNOWN);

        var transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);

        try {
            transaction.executeWithoutResult(status -> {
                importRepository.lockCollection();

                if (!importRepository.isEmpty()) {
                    throw new ConflictException("Target collection is not empty");
                }

                TransactionSynchronizationManager.registerSynchronization(
                        new TransactionSynchronization() {
                            @Override
                            public void afterCompletion(int status) {
                                completion.set(status);
                            }
                        });

                var fileIds = new HashMap<UUID, UUID>();
                var rulerDirectories = new HashMap<UUID, UUID>();
                var coinDirectories = new HashMap<UUID, UUID>();

                stageImages(backup, stagedOwners, fileIds,
                            rulerDirectories, coinDirectories);

                importRepository.restore(backup, fileIds,
                                         rulerDirectories, coinDirectories);
            });
        } catch (RuntimeException | Error e) {
            if (completion.get() == TransactionSynchronization.STATUS_ROLLED_BACK) {
                cleanup(stagedOwners);
            } else if (!stagedOwners.isEmpty()
                    && completion.get() != TransactionSynchronization.STATUS_COMMITTED) {
                // Commit outcome is uncertain; deleting images could corrupt a
                // successfully committed collection.
                log.error("Import transaction outcome unknown; reconcile Storage directories: {}",
                          stagedOwners.stream()
                                      .map(ImportMediaOwner::getStorageDirectoryId)
                                      .filter(java.util.Objects::nonNull)
                                      .toList(), e);
            }

            throw e;
        }

        log.info("Collection imported successfully");
        return createReport(backup, false, List.of());
    }

    private void stageImages(ValidatedBackup backup,
                             List<ImportMediaOwner> stagedOwners,
                             Map<UUID, UUID> fileIds,
                             Map<UUID, UUID> rulerDirectories,
                             Map<UUID, UUID> coinDirectories) {

        for (var ruler : backup.rulers()) {
            var portraitFileId = MapperUtils.unwrap(ruler.getPortraitFileId());
            if (portraitFileId == null) {
                continue;
            }

            var owner = new ImportMediaOwner(ruler.getId());
            stagedOwners.add(owner);

            stageImage(backup, owner, portraitFileId, fileIds);

            rulerDirectories.put(ruler.getId(), owner.getStorageDirectoryId());
        }

        for (var coin : backup.coins()) {
            var photoFileId = MapperUtils.unwrap(coin.getPhotoFileId());
            var mintMarkFileId = MapperUtils.unwrap(coin.getMintMarkFileId());
            if (photoFileId == null && mintMarkFileId == null) {
                continue;
            }

            var owner = new ImportMediaOwner(coin.getId());
            stagedOwners.add(owner);

            stageImage(backup, owner, photoFileId, fileIds);
            stageImage(backup, owner, mintMarkFileId, fileIds);

            coinDirectories.put(coin.getId(), owner.getStorageDirectoryId());
        }
    }

    private void stageImage(ValidatedBackup backup,
                            ImportMediaOwner owner,
                            UUID sourceFileId,
                            Map<UUID, UUID> fileIds) {
        if (sourceFileId == null) {
            return;
        }

        var image = backup.images().get(sourceFileId);
        var content = validator.decodeImage(image);

        try {
            var hash = HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(content));

            var targetFileId = mediaService.uploadPhoto(
                    owner,
                    null,
                    new ByteArrayResource(content),
                    hash,
                    image.getContentType().toString(),
                    image.getFileName());

            if (targetFileId == null || owner.getStorageDirectoryId() == null) {
                throw new IllegalStateException("Storage did not return media identifiers");
            }

            fileIds.put(sourceFileId, targetFileId);

        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new ServiceUnavailableException("Failed to stage backup image", e);
        }
    }

    private void cleanup(List<ImportMediaOwner> stagedOwners) {
        for (var owner : stagedOwners.reversed()) {
            var directoryId = owner.getStorageDirectoryId();

            if (directoryId == null) {
                continue;
            }

            try {
                directoryApi.deleteDirectory(directoryId, true);
            } catch (RestClientResponseException e) {
                if (!HttpStatus.NOT_FOUND.equals(e.getStatusCode())) {
                    log.error("Failed to clean up import directory: {}", directoryId, e);
                }
            } catch (RuntimeException e) {
                log.error("Failed to clean up import directory: {}", directoryId, e);
            }
        }
    }

    private static ImportReportDTO createReport(ValidatedBackup backup,
                                                boolean dryRun,
                                                List<String> warnings) {
        return new ImportReportDTO()
                .dryRun(dryRun)
                .periodCount((long) backup.periods().size())
                .rulerCount((long) backup.rulers().size())
                .recordCount((long) backup.coins().size())
                .coinCount(backup.coinCount())
                .imageCount((long) backup.images().size())
                .warnings(warnings);
    }

    // MediaService needs only an owner ID and a mutable Storage directory ID.
    // No managed entity is needed while staging a restore.
    @Getter
    @RequiredArgsConstructor
    private static class ImportMediaOwner implements StorageDirectoryAware {

        private final UUID id;

        @Setter
        private UUID storageDirectoryId;
    }
}
