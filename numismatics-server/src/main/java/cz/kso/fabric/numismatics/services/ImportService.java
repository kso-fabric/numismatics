package cz.kso.fabric.numismatics.services;

import cz.kso.fabric.common.api.StorageDirectoryAware;
import cz.kso.fabric.common.exceptions.ConflictException;
import cz.kso.fabric.common.exceptions.ServiceUnavailableException;
import cz.kso.fabric.common.exceptions.BadRequestException;
import cz.kso.fabric.numismatics.config.NumismaticsProperties;
import cz.kso.fabric.numismatics.exceptions.BackupTooLargeException;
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
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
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
    private final NumismaticsProperties properties;

    @Value("${NUMISMATICS_MAX_BACKUP_BYTES:268435456}")
    private long maxBackupBytes;

    // Do not annotate this method with @Transactional:
    // cleanup must happen AFTER the transaction has actually rolled back.
    public ImportReportDTO importCollection(Resource resource,
                                            Boolean dryRun) {
        var validateOnly = !Boolean.FALSE.equals(dryRun);

        log.info("Importing collection (dryRun={})", validateOnly);

        // TODO authorization

        Path upload = null;
        try {
            upload = Files.createTempFile(Path.of(properties.getTempDiscRoot()),
                                          "numismatics-import-", ".zip");
            copyUpload(resource, upload);

            var zip = openArchive(upload);
            try {
                ValidatedBackup backup;
                try {
                    backup = validator.validate(zip);
                } catch (IOException | IllegalArgumentException e) {
                    log.warn("Invalid collection ZIP", e);
                    throw new BadRequestException("Invalid collection ZIP or JSON");
                }
                return restoreValidated(zip, backup, validateOnly);
            } finally {
                try {
                    zip.close();
                } catch (IOException e) {
                    log.warn("Failed to close uploaded backup: {}", upload, e);
                }
            }
        } catch (IOException e) {
            throw new ServiceUnavailableException("Failed to prepare backup import", e);
        } finally {
            if (upload != null) {
                try {
                    Files.deleteIfExists(upload);
                } catch (IOException e) {
                    log.warn("Failed to delete uploaded backup: {}", upload, e);
                }
            }
        }
    }

    private ZipFile openArchive(Path upload) {
        try {
            return ZipFile.builder().setPath(upload).get();
        } catch (IOException | IllegalArgumentException e) {
            log.warn("Invalid collection ZIP", e);
            throw new BadRequestException("Invalid collection ZIP");
        }
    }

    private void copyUpload(Resource resource, Path upload) throws IOException {
        if (resource == null) {
            throw new BadRequestException("Missing backup");
        }

        try (var input = resource.getInputStream();
             var output = Files.newOutputStream(upload)) {
            var buffer = new byte[8192];
            long size = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                size += read;
                if (size > maxBackupBytes) {
                    throw new BackupTooLargeException("Backup exceeds configured upload limit");
                }
                output.write(buffer, 0, read);
            }
            if (size == 0) {
                throw new BadRequestException("Empty backup");
            }
        }
    }

    private ImportReportDTO restoreValidated(ZipFile zip, ValidatedBackup backup,
                                             boolean validateOnly) {
        if (validateOnly) {
            var warnings = new ArrayList<>(backup.warnings());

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

                stageImages(zip, backup, stagedOwners, fileIds,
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
        return createReport(backup, false, backup.warnings());
    }

    private void stageImages(ZipFile zip, ValidatedBackup backup,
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

            stageImage(zip, backup, owner, portraitFileId, "portrait", fileIds);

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

            stageImage(zip, backup, owner, photoFileId, "coinPhoto", fileIds);
            stageImage(zip, backup, owner, mintMarkFileId, "mintMark", fileIds);

            coinDirectories.put(coin.getId(), owner.getStorageDirectoryId());
        }
    }

    private void stageImage(ZipFile zip, ValidatedBackup backup,
                            ImportMediaOwner owner,
                            UUID sourceFileId,
                            String name,
                            Map<UUID, UUID> fileIds) {
        if (sourceFileId == null) {
            return;
        }

        var file = backup.files().get(sourceFileId);

        try (var input = zip.getInputStream(file.entry())) {
            var targetFileId = mediaService.uploadPhoto(
                    owner,
                    null,
                    new InputStreamResource(input),
                    file.metadata().getContentHash(),
                    file.metadata().getContentType(),
                    name);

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
                .imageCount((long) backup.files().size())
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
