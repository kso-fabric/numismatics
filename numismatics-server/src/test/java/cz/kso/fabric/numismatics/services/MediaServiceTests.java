package cz.kso.fabric.numismatics.services;

import cz.kso.fabric.common.exceptions.ServiceUnavailableException;
import cz.kso.fabric.numismatics.config.NumismaticsProperties;
import cz.kso.fabric.numismatics.entities.CoinEntity;
import cz.kso.fabric.numismatics.fixtures.ImageFixture;
import cz.kso.fabric.storage.client.DirectoryApi;
import cz.kso.fabric.storage.client.FileApi;
import cz.kso.fabric.storage.client.model.ItemDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.web.client.ResourceAccessException;

import java.io.File;
import java.nio.file.Files;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MediaServiceTests {

    private FileApi fileApi;
    private DirectoryApi directoryApi;
    private MediaService mediaService;
    private CoinEntity owner;
    private UUID directoryId;

    @BeforeEach
    void setup() {
        fileApi = mock(FileApi.class);
        directoryApi = mock(DirectoryApi.class);
        var configuration = mock(NumismaticsProperties.class);
        mediaService = new MediaService(fileApi, directoryApi, configuration);

        owner = new CoinEntity();
        owner.setId(UUID.randomUUID());
        directoryId = UUID.randomUUID();
        owner.setStorageDirectoryId(directoryId);

        var directory = new ItemDTO();
        directory.setId(directoryId);
        when(directoryApi.getDirectory(directoryId)).thenReturn(directory);
    }

    @Test
    void uploadPhoto_Success_DeletesTemporaryFile() throws Exception {
        var sentFile = new AtomicReference<File>();
        var newId = UUID.randomUUID();

        when(fileApi.uploadFile(eq("coinPhoto"), any(File.class), eq(directoryId),
                                anyString(), eq("image/png")))
                .thenAnswer(invocation -> {
                    sentFile.set(invocation.getArgument(1));
                    assertArrayEquals(ImageFixture.bytes(),
                                      Files.readAllBytes(sentFile.get().toPath()));
                    var result = new ItemDTO();
                    result.setId(newId);
                    return result;
                });

        var result = mediaService.uploadPhoto(owner, null,
                                              new ByteArrayResource(ImageFixture.bytes()), ImageFixture.sha256(),
                                              "image/png", "coinPhoto");

        assertEquals(newId, result);
        assertNotNull(sentFile.get());
        assertFalse(Files.exists(sentFile.get().toPath()));
    }

    @Test
    void uploadPhoto_StorageFailure_DeletesTemporaryFile() {
        var sentFile = new AtomicReference<File>();
        when(fileApi.uploadFile(eq("coinPhoto"), any(File.class), eq(directoryId),
                                isNull(), eq("image/png")))
                .thenAnswer(invocation -> {
                    sentFile.set(invocation.getArgument(1));
                    throw new ResourceAccessException("Storage disconnected");
                });

        assertThrows(ServiceUnavailableException.class, () ->
                mediaService.uploadPhoto(owner, null,
                                         new ByteArrayResource(ImageFixture.bytes()), null,
                                         "image/png", "coinPhoto"));

        assertNotNull(sentFile.get());
        assertFalse(Files.exists(sentFile.get().toPath()));
    }
}
