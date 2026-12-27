package cz.kso.fabric.numismatics.services;

import cz.kso.fabric.common.api.StorageDirectoryAware;
import cz.kso.fabric.common.exceptions.ChecksumMismatchException;
import cz.kso.fabric.common.exceptions.ServiceUnavailableException;
import cz.kso.fabric.common.exceptions.UnsupportedMediaTypeException;
import cz.kso.fabric.numismatics.config.NumismaticsProperties;
import cz.kso.fabric.storage.client.DirectoryApi;
import cz.kso.fabric.storage.client.FileApi;
import cz.kso.fabric.storage.client.model.CreateDirectoryRequest;
import cz.kso.fabric.storage.client.model.ItemDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class MediaService {

    private static final List<String> SUPPORTED_CONTENT_TYPES = List.of(
            "image/jpeg",
            "image/jpg",
            "image/png",
            "image/webp"
    );

    private final FileApi fileApi;
    private final DirectoryApi directoryApi;
    private final NumismaticsProperties properties;

    private static void checkHash(Path path,
                                  String contentHash) throws NoSuchAlgorithmException, IOException {
        if (contentHash == null) {
            log.info("contentHash is empty, skipping check");
            return;
        }

        var digest = MessageDigest.getInstance("SHA-256");
        try (var input = new DigestInputStream(Files.newInputStream(path), digest)) {
            input.transferTo(OutputStream.nullOutputStream());
        }
        var hash = HexFormat.of().formatHex(digest.digest());
        log.info("Checking hash: {}", hash);
        if (!hash.equalsIgnoreCase(contentHash)) {
            throw new ChecksumMismatchException();
        }
    }

    public void deleteDirectory(StorageDirectoryAware entity) {
        if (entity.getStorageDirectoryId() == null) {
            return;
        }

        try {
            directoryApi.deleteDirectory(entity.getStorageDirectoryId(), true);
        } catch (RestClientResponseException e) {
            log.error("Storage request failed", e);
            throw new ServiceUnavailableException("Storage request failed", e);
        } catch (ResourceAccessException e) {
            log.error("Storage is unavailable", e);
            throw new ServiceUnavailableException("Storage is unavailable", e);
        }
    }

    public UUID uploadPhoto(StorageDirectoryAware entity,
                            UUID fileId,
                            Resource body,
                            String contentHash,
                            String contentType,
                            String name) throws IOException, NoSuchAlgorithmException {
        validateContentType(contentType);
        var tempFile = Files.createTempFile("numismatics-", ".tmp");
        try {
            try (var input = body.getInputStream()) {
                Files.copy(input, tempFile, StandardCopyOption.REPLACE_EXISTING);
            }

            checkHash(tempFile, contentHash);
            var dir = getDirectory(entity);

            if (fileId != null) {
                try {
                    fileApi.updateFileContent(fileId,
                                              tempFile.toFile(),
                                              contentHash,
                                              contentType);
                    return fileId;
                } catch (RestClientResponseException e) {
                    if (!HttpStatus.NOT_FOUND.equals(e.getStatusCode())) {
                        throw e;
                    }
                    log.warn("{} file not found", name);
                }
            }

            log.info("{} file does not exists, creating new one", name);
            return fileApi.uploadFile(name,
                                      tempFile.toFile(),
                                      dir.getId(),
                                      contentHash,
                                      contentType)
                    .getId();

        } catch (RestClientResponseException e) {
            log.error("Storage request failed", e);
            throw new ServiceUnavailableException("Storage request failed", e);
        } catch (ResourceAccessException e) {
            log.error("Storage is unavailable", e);
            throw new ServiceUnavailableException("Storage is unavailable", e);
        } finally {
            try {
                Files.deleteIfExists(tempFile);
            } catch (IOException e) {
                log.warn("Failed to delete temporary file: {}", tempFile, e);
            }
        }
    }

    private ItemDTO getDirectory(StorageDirectoryAware entity) {
        if (entity.getStorageDirectoryId() != null) {
            try {
                return directoryApi.getDirectory(entity.getStorageDirectoryId());
            } catch (RestClientResponseException e) {
                if (!HttpStatus.NOT_FOUND.equals(e.getStatusCode())) {
                    throw e;
                }
                log.warn("Storage directory not found");
            }
        }
        return createDirectory(entity);
    }

    private ItemDTO createDirectory(StorageDirectoryAware entity) {
        log.info("Creating new directory for coin: {}", entity.getId());
        var req = new CreateDirectoryRequest()
                .name(entity.getId().toString())
                .parentId(properties.getStorage().getDirectoryId());
        var dir = directoryApi.createDirectory(req);
        log.info("Directory for coin: {} created: {}", entity.getId(), dir.getId());
        entity.setStorageDirectoryId(dir.getId());
        return dir;
    }

    private void validateContentType(String contentType) {
        if (!SUPPORTED_CONTENT_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new UnsupportedMediaTypeException("%s is not supported", contentType);
        }
    }
}
