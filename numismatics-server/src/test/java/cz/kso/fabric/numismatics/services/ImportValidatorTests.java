package cz.kso.fabric.numismatics.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import cz.kso.fabric.common.exceptions.BadRequestException;
import cz.kso.fabric.numismatics.exceptions.BackupTooLargeException;
import cz.kso.fabric.numismatics.fixtures.BackupFixture;
import cz.kso.fabric.numismatics.fixtures.ImageFixture;
import cz.kso.fabric.numismatics.services.imports.ImportValidator;
import cz.kso.fabric.numismatics.services.imports.ValidatedBackup;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openapitools.jackson.nullable.JsonNullableModule;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ImportValidatorTests {

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .registerModule(new JsonNullableModule());

    @TempDir
    Path disk;

    private ImportValidator validator;

    @BeforeEach
    void setup() {
        validator = new ImportValidator(objectMapper);
        ReflectionTestUtils.setField(validator, "maxFileBytes", 1024L);
        ReflectionTestUtils.setField(validator, "maxExpandedBytes", 65536L);
        ReflectionTestUtils.setField(validator, "maxJsonBytes", 16384L);
        ReflectionTestUtils.setField(validator, "maxEntries", 100);
    }

    private ValidatedBackup validate(byte[] bytes) throws Exception {
        var path = Files.write(disk.resolve("backup.zip"), bytes);
        try (var zip = ZipFile.builder().setPath(path).get()) {
            return validator.validate(zip);
        }
    }

    private ValidatedBackup validate(ObjectNode json) throws Exception {
        return validate(BackupFixture.zip(json));
    }

    @Test
    void validate_ValidBackup_CountsPhysicalCoinsAndImages() throws Exception {
        var result = validate(BackupFixture.withImages());

        assertEquals(2, result.periods().size());
        assertEquals(2, result.rulers().size());
        assertEquals(2, result.coins().size());
        assertEquals(3L, result.coinCount());
        assertEquals(3, result.files().size());
        assertTrue(result.warnings().isEmpty());
    }

    @Test
    void validate_ExplicitNullDefaultRuler_IsAllowed() {
        var json = BackupFixture.collection();
        ((ObjectNode) json.get("periods").get(0)).putNull("defaultRuler");

        assertDoesNotThrow(() -> validate(json));
    }

    @Test
    void validate_UnsafeEntry_RejectsBackup() {
        var entries = BackupFixture.entries(BackupFixture.withImages());
        entries.put("media/../portrait.png", ImageFixture.bytes());

        assertThrows(BadRequestException.class, () -> validate(BackupFixture.zipEntries(entries)));
    }

    @Test
    void validate_DuplicateFileId_RejectsBackup() {
        var entries = BackupFixture.entries(BackupFixture.withImages());
        entries.put("media/" + UUID.randomUUID() + "/" + BackupFixture.PHOTO, ImageFixture.bytes());

        assertThrows(BadRequestException.class, () -> validate(BackupFixture.zipEntries(entries)));
    }

    @Test
    void validate_SymbolicLink_RejectsBackup() throws Exception {
        var entries = BackupFixture.entries(BackupFixture.withImages());
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipArchiveOutputStream(bytes)) {
            for (var entry : entries.entrySet()) {
                var item = new ZipArchiveEntry(entry.getKey());
                if (entry.getKey().equals(BackupFixture.path(BackupFixture.PHOTO))) {
                    item.setUnixMode(0120777);
                }
                zip.putArchiveEntry(item);
                zip.write(entry.getValue());
                zip.closeArchiveEntry();
            }
        }
        assertThrows(BadRequestException.class, () -> validate(bytes.toByteArray()));
    }

    @Test
    void validate_DuplicateManifestFile_RejectsBackup() {
        var json = BackupFixture.withImages();
        var files = (com.fasterxml.jackson.databind.node.ArrayNode) json.get("files");
        files.add(files.get(0).deepCopy());

        assertThrows(BadRequestException.class, () -> validate(json));
    }

    @Test
    void validate_MissingMedia_RejectsBackup() {
        var entries = BackupFixture.entries(BackupFixture.withImages());
        entries.remove(BackupFixture.path(BackupFixture.PHOTO));

        assertThrows(BadRequestException.class, () -> validate(BackupFixture.zipEntries(entries)));
    }

    @Test
    void validate_ChecksumMismatch_RejectsBackup() {
        var entries = BackupFixture.entries(BackupFixture.withImages());
        entries.put(BackupFixture.path(BackupFixture.PHOTO), new byte[] {1, 2, 3});

        assertThrows(BadRequestException.class, () -> validate(BackupFixture.zipEntries(entries)));
    }

    @Test
    void validate_UnreferencedImage_SkipsWithWarning() throws Exception {
        var json = BackupFixture.withImages();
        ((ObjectNode) json.get("rulers").get(0)).putNull("portraitFileId");

        var backup = validate(json);
        assertEquals(2, backup.files().size());
        assertFalse(backup.warnings().isEmpty());
    }

    @Test
    void validate_AnyMimeType_IsAllowed() {
        var json = BackupFixture.withImages();
        ((ObjectNode) json.get("files").get(0)).put("contentType", "application/octet-stream");

        assertDoesNotThrow(() -> validate(json));
    }

    @Test
    void validate_FileExceedsConfiguredLimit_RejectsBackup() {
        ReflectionTestUtils.setField(validator, "maxFileBytes", 8L);

        assertThrows(BackupTooLargeException.class, () -> validate(BackupFixture.withImages()));
    }

    @Test
    void validate_BackupExceedsConfiguredLimit_RejectsBackup() {
        ReflectionTestUtils.setField(validator, "maxExpandedBytes", 100L);

        assertThrows(BackupTooLargeException.class, () -> validate(BackupFixture.withImages()));
    }

    @Test
    void validate_NegativeQuantity_RejectsBackup() {
        var json = BackupFixture.collection();
        ((ObjectNode) json.get("coins").get(0)).put("quantity", -1);

        assertThrows(BadRequestException.class, () -> validate(json));
    }

    @Test
    void validate_DuplicateMembership_RejectsBackup() {
        var json = BackupFixture.collection();
        ((ObjectNode) json.get("coins").get(0)).putArray("periodIds")
                .add(BackupFixture.PERIOD.toString()).add(BackupFixture.PERIOD.toString());

        assertThrows(BadRequestException.class, () -> validate(json));
    }
}
