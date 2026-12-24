package cz.kso.fabric.numismatics.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import cz.kso.fabric.common.exceptions.BadRequestException;
import cz.kso.fabric.numismatics.api.model.CollectionBackupDTO;
import cz.kso.fabric.numismatics.fixtures.BackupFixture;
import cz.kso.fabric.numismatics.services.imports.ImportValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openapitools.jackson.nullable.JsonNullableModule;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class ImportValidatorTests {

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .registerModule(new JsonNullableModule());

    private ImportValidator validator;

    @BeforeEach
    void setup() {
        validator = new ImportValidator();
        ReflectionTestUtils.setField(validator, "maxImageBytes", 1024L);
        ReflectionTestUtils.setField(validator, "maxBackupBytes", 4096L);
    }

    private CollectionBackupDTO dto(ObjectNode json) throws Exception {
        return objectMapper.treeToValue(json, CollectionBackupDTO.class);
    }

    @Test
    void validate_ValidBackup_CountsPhysicalCoinsAndImages() throws Exception {
        var result = validator.validate(dto(BackupFixture.withImages()));

        assertEquals(2, result.periods().size());
        assertEquals(2, result.rulers().size());
        assertEquals(2, result.coins().size());
        assertEquals(3L, result.coinCount());
        assertEquals(3, result.images().size());
    }

    @Test
    void validate_ExplicitNullDefaultRuler_IsAllowed() throws Exception {
        var json = BackupFixture.collection();
        ((ObjectNode) json.get("periods").get(0)).putNull("defaultRuler");

        assertDoesNotThrow(() -> validator.validate(dto(json)));
    }

    @Test
    void validate_UnsafeFileName_RejectsBackup() throws Exception {
        var json = BackupFixture.withImages();
        ((ObjectNode) json.get("images").get(0)).put("fileName", "../portrait.png");
        var backup = dto(json);

        assertThrows(BadRequestException.class, () -> validator.validate(backup));
    }

    @Test
    void validate_UnreferencedImage_RejectsBackup() throws Exception {
        var json = BackupFixture.withImages();
        ((ObjectNode) json.get("rulers").get(0)).putNull("portraitFileId");
        var backup = dto(json);

        assertThrows(BadRequestException.class, () -> validator.validate(backup));
    }

    @Test
    void validate_ImageExceedsConfiguredLimit_RejectsBackup() throws Exception {
        ReflectionTestUtils.setField(validator, "maxImageBytes", 8L);
        var backup = dto(BackupFixture.withImages());

        assertThrows(BadRequestException.class, () -> validator.validate(backup));
    }

    @Test
    void validate_BackupExceedsConfiguredLimit_RejectsBackup() throws Exception {
        ReflectionTestUtils.setField(validator, "maxBackupBytes", 100L);
        var backup = dto(BackupFixture.withImages());

        assertThrows(BadRequestException.class, () -> validator.validate(backup));
    }

    @Test
    void validate_NegativeQuantity_RejectsBackup() throws Exception {
        var json = BackupFixture.collection();
        ((ObjectNode) json.get("coins").get(0)).put("quantity", -1);
        var backup = dto(json);

        assertThrows(BadRequestException.class, () -> validator.validate(backup));
    }
}
