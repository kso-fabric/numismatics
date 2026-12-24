package cz.kso.fabric.numismatics.api;

import cz.kso.fabric.numismatics.fixtures.ImageFixture;
import cz.kso.fabric.storage.client.model.CreateDirectoryRequest;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MediaApiTests extends ApiTestBase {

    @TempDir
    Path disk;

    enum Slot {
        COIN_PHOTO("coin", "photo", "photoFileId", "photo_file_id", "coinPhoto"),
        COIN_MINT_MARK("coin", "mint-mark", "mintMarkFileId", "mint_mark_file_id", "mintMark"),
        RULER_PORTRAIT("ruler", "portrait", "portraitFileId", "portrait_file_id", "portrait");

        final String table;
        final String route;
        final String field;
        final String column;
        final String fileName;

        Slot(String table, String route, String field, String column, String fileName) {
            this.table = table;
            this.route = route;
            this.field = field;
            this.column = column;
            this.fileName = fileName;
        }

        String path(UUID owner) {
            return "/" + table + "/" + owner + "/" + route;
        }
    }

    private UUID seedOwner(Slot slot) {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand", period);
        return slot == Slot.RULER_PORTRAIT ? ruler : seedCoin(period, ruler);
    }

    private void setMedia(Slot slot, UUID owner, UUID directory, UUID file) {
        jdbcTemplate.update("UPDATE " + slot.table + " SET storage_directory_id = ?, "
                            + slot.column + " = ? WHERE id = ?", directory, file, owner);
    }

    private UUID fileId(Slot slot, UUID owner) {
        return jdbcTemplate.queryForObject("SELECT " + slot.column
                + " FROM " + slot.table + " WHERE id = ?", UUID.class, owner);
    }

    private UUID directoryId(Slot slot, UUID owner) {
        return jdbcTemplate.queryForObject("SELECT storage_directory_id FROM "
                + slot.table + " WHERE id = ?", UUID.class, owner);
    }

    private Response upload(Slot slot, UUID owner, String hash, String type) {
        var request = api().contentType("application/octet-stream")
                .header("X-Content-Type", type)
                .body(ImageFixture.bytes());
        if (hash != null) {
            request.header("X-Content-SHA256", hash);
        }
        return request.put(slot.path(owner));
    }

    private void stubCreate(UUID dir, UUID file, Slot slot) {
        when(directoryApi.createDirectory(any(CreateDirectoryRequest.class)))
                .thenReturn(storageItem(dir, "owner", null));
        when(fileApi.uploadFile(eq(slot.fileName), any(File.class), eq(dir),
                                nullable(String.class), anyString()))
                .thenAnswer(invocation -> {
                    File sent = invocation.getArgument(1);
                    assertArrayEquals(ImageFixture.bytes(), Files.readAllBytes(sent.toPath()));
                    return storageItem(file, slot.fileName, invocation.getArgument(4));
                });
    }

    @ParameterizedTest
    @EnumSource(Slot.class)
    void uploadMedia_NoExistingDirectory_CreatesDirectoryAndStoresFileId(Slot slot)
            throws Exception {
        var owner = seedOwner(slot);
        var dir = UUID.randomUUID();
        var file = UUID.randomUUID();
        stubCreate(dir, file, slot);

        var response = status(200, upload(slot, owner, ImageFixture.sha256(), "image/png"));
        assertEquals(file.toString(), response.jsonPath().getString(slot.field));
        assertEquals(file, fileId(slot, owner));
        assertEquals(dir, directoryId(slot, owner));

        var directoryRequest = ArgumentCaptor.forClass(CreateDirectoryRequest.class);
        verify(directoryApi).createDirectory(directoryRequest.capture());
        assertEquals(owner.toString(), directoryRequest.getValue().getName());
        assertEquals(STORAGE_ROOT, directoryRequest.getValue().getParentId());
        verify(fileApi).uploadFile(eq(slot.fileName), any(File.class), eq(dir),
                                   eq(ImageFixture.sha256()), eq("image/png"));
    }

    @ParameterizedTest
    @EnumSource(Slot.class)
    void updateMedia_ExistingFile_PreservesUuid(Slot slot) throws Exception {
        var owner = seedOwner(slot);
        var dir = UUID.randomUUID();
        var file = UUID.randomUUID();
        setMedia(slot, owner, dir, file);
        when(directoryApi.getDirectory(dir)).thenReturn(storageItem(dir, "owner", null));

        status(200, upload(slot, owner, ImageFixture.sha256(), "image/png"));

        verify(fileApi).updateFileContent(eq(file), any(File.class),
                                          eq(ImageFixture.sha256()), eq("image/png"));
        verify(fileApi, never()).uploadFile(anyString(), any(File.class), any(),
                                           nullable(String.class), anyString());
        verify(directoryApi, never()).createDirectory(any());
        assertEquals(file, fileId(slot, owner));
        assertEquals(dir, directoryId(slot, owner));
    }

    @Test
    void updateMedia_StorageFileMissing_ReuploadsAndRemapsReference() {
        var slot = Slot.COIN_PHOTO;
        var owner = seedOwner(slot);
        var dir = UUID.randomUUID();
        var oldFile = UUID.randomUUID();
        var newFile = UUID.randomUUID();
        setMedia(slot, owner, dir, oldFile);
        when(directoryApi.getDirectory(dir)).thenReturn(storageItem(dir, "owner", null));
        doThrow(new HttpClientErrorException(HttpStatus.NOT_FOUND))
                .when(fileApi).updateFileContent(eq(oldFile), any(File.class),
                                                isNull(), eq("image/png"));
        when(fileApi.uploadFile(eq(slot.fileName), any(File.class), eq(dir),
                                isNull(), eq("image/png")))
                .thenReturn(storageItem(newFile, slot.fileName, "image/png"));

        status(200, upload(slot, owner, null, "image/png"));
        assertEquals(newFile, fileId(slot, owner));
        assertEquals(dir, directoryId(slot, owner));
    }

    @Test
    void uploadMedia_StorageDirectoryMissing_RecreatesDirectory() {
        var slot = Slot.COIN_PHOTO;
        var owner = seedOwner(slot);
        var oldDir = UUID.randomUUID();
        var newDir = UUID.randomUUID();
        var file = UUID.randomUUID();
        setMedia(slot, owner, oldDir, null);
        when(directoryApi.getDirectory(oldDir))
                .thenThrow(new HttpClientErrorException(HttpStatus.NOT_FOUND));
        stubCreate(newDir, file, slot);

        status(200, upload(slot, owner, null, "image/png"));
        assertEquals(newDir, directoryId(slot, owner));
        assertEquals(file, fileId(slot, owner));
    }

    @Test
    void uploadMedia_ChecksumMismatch_Returns422WithoutStorageWrites() {
        var slot = Slot.COIN_PHOTO;
        var owner = seedOwner(slot);

        error(422, upload(slot, owner, "0".repeat(64), "image/png"));
        verifyNoInteractions(fileApi, directoryApi);
        assertNull(fileId(slot, owner));
        assertNull(directoryId(slot, owner));
    }

    @Test
    void uploadMedia_UnsupportedMime_Returns415() {
        var slot = Slot.COIN_PHOTO;
        var owner = seedOwner(slot);
        stubCreate(UUID.randomUUID(), UUID.randomUUID(), slot);

        error(415, upload(slot, owner, null, "text/plain"));
        assertNull(fileId(slot, owner));
    }

    @Test
    void uploadMedia_StorageUnavailable_Returns503WithoutReference() {
        var slot = Slot.COIN_PHOTO;
        var owner = seedOwner(slot);
        when(directoryApi.createDirectory(any(CreateDirectoryRequest.class)))
                .thenThrow(new ResourceAccessException("Storage offline"));

        error(503, upload(slot, owner, null, "image/png"));
        assertNull(fileId(slot, owner));
        assertNull(directoryId(slot, owner));
        verifyNoInteractions(fileApi);
    }

    @ParameterizedTest
    @EnumSource(Slot.class)
    void downloadMedia_ExistingFile_ReturnsOriginalBytes(Slot slot) throws Exception {
        var owner = seedOwner(slot);
        var fileId = UUID.randomUUID();
        setMedia(slot, owner, UUID.randomUUID(), fileId);
        var downloaded = Files.write(disk.resolve("image.png"), ImageFixture.bytes());
        when(fileApi.downloadFile(fileId)).thenReturn(downloaded.toFile());

        var response = status(200, get(slot.path(owner)));
        assertArrayEquals(ImageFixture.bytes(), response.asByteArray());
        assertTrue(response.contentType().startsWith("image/png"), response.contentType());
        verify(fileApi).downloadFile(fileId);
    }

    @ParameterizedTest
    @EnumSource(Slot.class)
    void downloadMedia_MissingReference_Returns404(Slot slot) {
        var owner = seedOwner(slot);
        error(404, get(slot.path(owner)));
        verifyNoInteractions(fileApi);
    }

    @ParameterizedTest
    @EnumSource(Slot.class)
    void deleteMedia_ExistingFile_ClearsOnlyReference(Slot slot) {
        var owner = seedOwner(slot);
        var file = UUID.randomUUID();
        var directory = UUID.randomUUID();
        setMedia(slot, owner, directory, file);

        noContent(api().delete(slot.path(owner)));
        assertNull(fileId(slot, owner));
        assertEquals(directory, directoryId(slot, owner));
        verify(fileApi).deleteFile(file);
        verify(directoryApi, never()).deleteDirectory(any(), anyBoolean());
    }

    @ParameterizedTest
    @EnumSource(Slot.class)
    void deleteMedia_AlreadyAbsent_IsIdempotent(Slot slot) {
        var owner = seedOwner(slot);
        noContent(api().delete(slot.path(owner)));
        verifyNoInteractions(fileApi, directoryApi);
    }

    @Test
    void deleteCoin_ManagedDirectory_RecursivelyDeletesIt() {
        var slot = Slot.COIN_PHOTO;
        var owner = seedOwner(slot);
        var directory = UUID.randomUUID();
        setMedia(slot, owner, directory, UUID.randomUUID());

        noContent(api().delete("/coin/" + owner));
        verify(directoryApi).deleteDirectory(directory, true);
        assertEquals(0L, count("coin"));
    }
}
