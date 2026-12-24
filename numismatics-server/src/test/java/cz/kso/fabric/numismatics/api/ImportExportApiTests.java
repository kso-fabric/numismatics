package cz.kso.fabric.numismatics.api;

import com.fasterxml.jackson.databind.node.ObjectNode;
import cz.kso.fabric.numismatics.fixtures.BackupFixture;
import cz.kso.fabric.numismatics.fixtures.ImageFixture;
import cz.kso.fabric.storage.client.model.CreateDirectoryRequest;
import io.restassured.response.Response;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.client.ResourceAccessException;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static cz.kso.fabric.numismatics.fixtures.BackupFixture.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ImportExportApiTests extends ApiTestBase {

    @TempDir
    Path disk;

    private Response restore(ObjectNode backup, boolean dryRun) {
        return api().contentType("application/json")
                .queryParam("dryRun", dryRun)
                .body(backup.toString()).post("/import/json");
    }

    private void report(Response response, boolean dryRun, long images) {
        var result = status(200, response).jsonPath();
        assertEquals(dryRun, result.getBoolean("dryRun"));
        assertEquals(2L, result.getLong("periodCount"));
        assertEquals(2L, result.getLong("rulerCount"));
        assertEquals(2L, result.getLong("recordCount"));
        assertEquals(3L, result.getLong("coinCount"));
        assertEquals(images, result.getLong("imageCount"));
        assertNotNull(result.getList("warnings"));
    }

    private void emptyCollection() {
        for (var table : List.of("period", "ruler", "coin",
                                 "period_ruler", "period_coin", "ruler_coin")) {
            assertEquals(0L, count(table), table);
        }
    }

    @Test
    void importCollection_DefaultDryRun_NoDatabaseOrStorageWrites() {
        var response = post("/import/json", BackupFixture.withImages().toString());
        report(response, true, 3);
        emptyCollection();
        verifyNoInteractions(fileApi, directoryApi);
    }

    @Test
    void importCollection_DryRunNonEmptyTarget_ReportsWarning() {
        seedPeriod("Existing", 0);

        var response = restore(BackupFixture.collection(), true);
        report(response, true, 0);
        assertFalse(response.jsonPath().getList("warnings").isEmpty());
        assertEquals(1L, count("period"));
        assertEquals(0L, count("coin"));
        verifyNoInteractions(fileApi, directoryApi);
    }

    @Test
    void importCollection_CommitNonEmptyTarget_ReturnsConflictBeforeStaging() {
        seedPeriod("Existing", 0);
        error(409, restore(BackupFixture.withImages(), false));
        assertEquals(1L, count("period"));
        assertEquals(0L, count("coin"));
        verifyNoInteractions(fileApi, directoryApi);
    }

    @Test
    void importCollection_UnknownCoinPeriod_RejectsBeforeWrites() {
        var backup = BackupFixture.collection();
        ((ObjectNode) backup.get("coins").get(0))
                .putArray("periodIds").add(UUID.randomUUID().toString());

        error(400, restore(backup, false));
        emptyCollection();
        verifyNoInteractions(fileApi, directoryApi);
    }

    @Test
    void importCollection_DuplicateNames_RejectsBeforeWrites() {
        var backup = BackupFixture.collection();
        ((ObjectNode) backup.get("periods").get(1)).put("name", "ALPHA");

        error(400, restore(backup, false));
        emptyCollection();
    }

    @Test
    void importCollection_DefaultRulerNotMember_RejectsBeforeWrites() {
        var backup = BackupFixture.collection();
        ((ObjectNode) backup.get("periods").get(0))
                .put("defaultRuler", SECOND_RULER.toString());

        error(400, restore(backup, false));
        emptyCollection();
    }

    @Test
    void importCollection_NullDefaultRuler_ValidDryRun() {
        var backup = BackupFixture.collection();
        ((ObjectNode) backup.get("periods").get(0)).putNull("defaultRuler");

        report(restore(backup, true), true, 0);
        emptyCollection();
    }

    @Test
    void importCollection_InvalidBase64_RejectsBeforeWrites() {
        var backup = BackupFixture.withImages();
        ((ObjectNode) backup.get("images").get(0)).put("contentBase64", "not-base64!");

        error(400, restore(backup, false));
        emptyCollection();
        verifyNoInteractions(fileApi, directoryApi);
    }

    @Test
    void importCollection_MismatchedImageSignature_RejectsBeforeWrites() {
        var backup = BackupFixture.withImages();
        ((ObjectNode) backup.get("images").get(0)).put("contentType", "image/jpeg");

        error(400, restore(backup, false));
        emptyCollection();
        verifyNoInteractions(fileApi, directoryApi);
    }

    @Test
    void importCollection_ImageReferenceMissing_RejectsBeforeWrites() {
        var backup = BackupFixture.withImages();
        ((ObjectNode) backup.get("coins").get(0)).put("photoFileId", UUID.randomUUID().toString());

        error(400, restore(backup, false));
        emptyCollection();
        verifyNoInteractions(fileApi, directoryApi);
    }

    @Test
    void importCollection_ValidBackup_PreservesIdsTimestampsValuesAndMemberships() {
        report(restore(BackupFixture.collection(), false), false, 0);
        assertEquals(2L, count("period"));
        assertEquals(2L, count("ruler"));
        assertEquals(2L, count("coin"));
        assertEquals(2L, count("period_ruler"));
        assertEquals(3L, count("period_coin"));
        assertEquals(3L, count("ruler_coin"));

        var period = status(200, get("/period/" + PERIOD));
        assertEquals(RULER.toString(), period.jsonPath().getString("defaultRuler"));
        var ruler = status(200, get("/ruler/" + RULER));
        ids(ruler, "periodIds", PERIOD, SECOND_PERIOD);

        var coin = status(200, get("/coin/" + COIN));
        ids(coin, "periodIds", PERIOD, SECOND_PERIOD);
        ids(coin, "rulerIds", RULER, SECOND_RULER);
        assertEquals("Poznámka", coin.jsonPath().getString("notes"));
        assertDecimal(coin, "purchasePrice", "123.45");
        assertDecimal(coin, "averageWeight", "28.5");
        assertNull(coin.jsonPath().get("weight"));
        assertNull(coin.jsonPath().get("photoFileId"));
        for (var response : List.of(period, ruler, coin)) {
            assertEquals(OffsetDateTime.parse(CREATED).toInstant(),
                    OffsetDateTime.parse(response.jsonPath().getString("createdAt")).toInstant());
            assertEquals(OffsetDateTime.parse(UPDATED).toInstant(),
                    OffsetDateTime.parse(response.jsonPath().getString("updatedAt")).toInstant());
        }
        var zero = status(200, get("/coin/" + SECOND_COIN));
        assertEquals(0L, zero.jsonPath().getLong("quantity"));
        assertDecimal(zero, "purchasePrice", "0");
        verifyNoInteractions(fileApi, directoryApi);
    }

    @Test
    void importCollection_ConcurrentCommits_OnlyOneCanRestore() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            java.util.concurrent.Callable<Integer> commit = () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Start signal timed out");
                }
                return restore(BackupFixture.collection(), false).statusCode();
            };
            var first = pool.submit(commit);
            var second = pool.submit(commit);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            var statuses = java.util.stream.Stream.of(
                    first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS))
                    .sorted().toList();
            assertEquals(List.of(200, 409), statuses);
            assertEquals(2L, count("coin"));
            assertEquals(2L, count("ruler"));
            assertEquals(2L, count("period"));
        } finally {
            start.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void importCollection_Images_RemapsStorageIdsAndSharesCoinDirectory() throws Exception {
        var rulerDir = UUID.randomUUID();
        var coinDir = UUID.randomUUID();
        var newPortrait = UUID.randomUUID();
        var newPhoto = UUID.randomUUID();
        var newMintMark = UUID.randomUUID();
        stubDirectories(rulerDir, coinDir);
        var ids = Map.of("portrait", newPortrait, "coinPhoto", newPhoto, "mintMark", newMintMark);
        when(fileApi.uploadFile(anyString(), any(File.class), any(UUID.class),
                                anyString(), eq("image/png")))
                .thenAnswer(invocation -> {
                    String name = invocation.getArgument(0);
                    File upload = invocation.getArgument(1);
                    assertArrayEquals(ImageFixture.bytes(), Files.readAllBytes(upload.toPath()));
                    assertEquals(ImageFixture.sha256(), invocation.getArgument(3));
                    return storageItem(ids.get(name), name, "image/png");
                });

        report(restore(BackupFixture.withImages(), false), false, 3);
        var ruler = status(200, get("/ruler/" + RULER));
        var coin = status(200, get("/coin/" + COIN));
        assertEquals(newPortrait.toString(), ruler.jsonPath().getString("portraitFileId"));
        assertEquals(newPhoto.toString(), coin.jsonPath().getString("photoFileId"));
        assertEquals(newMintMark.toString(), coin.jsonPath().getString("mintMarkFileId"));
        assertEquals(rulerDir, directory("ruler", RULER));
        assertEquals(coinDir, directory("coin", COIN));
        assertNull(directory("coin", SECOND_COIN));
        verify(directoryApi, times(2)).createDirectory(any(CreateDirectoryRequest.class));
        verify(fileApi).uploadFile(eq("portrait"), any(File.class), eq(rulerDir),
                                   anyString(), eq("image/png"));
        verify(fileApi).uploadFile(eq("coinPhoto"), any(File.class), eq(coinDir),
                                   anyString(), eq("image/png"));
        verify(fileApi).uploadFile(eq("mintMark"), any(File.class), eq(coinDir),
                                   anyString(), eq("image/png"));
        verify(directoryApi, never()).deleteDirectory(any(), anyBoolean());
    }

    @Test
    void importCollection_StorageFailureAfterFirstUpload_RollsBackAndCleansDirectories() {
        var rulerDir = UUID.randomUUID();
        var coinDir = UUID.randomUUID();
        stubDirectories(rulerDir, coinDir);
        when(fileApi.uploadFile(eq("portrait"), any(File.class), eq(rulerDir),
                                anyString(), eq("image/png")))
                .thenReturn(storageItem(UUID.randomUUID(), "portrait", "image/png"));
        when(fileApi.uploadFile(eq("coinPhoto"), any(File.class), eq(coinDir),
                                anyString(), eq("image/png")))
                .thenThrow(new ResourceAccessException("Storage disconnected"));

        error(503, restore(BackupFixture.withImages(), false));
        emptyCollection();
        verify(directoryApi).deleteDirectory(rulerDir, true);
        verify(directoryApi).deleteDirectory(coinDir, true);
    }

    @Test
    void importCollection_DatabaseFailureAfterStaging_CleansDirectoriesAndRollsBack() {
        var rulerDir = UUID.randomUUID();
        var coinDir = UUID.randomUUID();
        stubDirectories(rulerDir, coinDir);
        when(fileApi.uploadFile(anyString(), any(File.class), any(UUID.class),
                                anyString(), eq("image/png")))
                .thenAnswer(invocation -> storageItem(UUID.randomUUID(),
                                                      invocation.getArgument(0), "image/png"));

        // Fail the second coin INSERT, after the first coin and relationships.
        jdbcTemplate.execute("""
                ALTER TABLE coin ADD CONSTRAINT test_restore_failure
                CHECK (denomination <> 'Krejcar')
                """);
        try {
            var response = restore(BackupFixture.withImages(), false);
            assertTrue(response.statusCode() >= 400, response.asString());
            emptyCollection();
            verify(fileApi, times(3)).uploadFile(anyString(), any(File.class), any(UUID.class),
                                                  anyString(), eq("image/png"));
            verify(directoryApi).deleteDirectory(rulerDir, true);
            verify(directoryApi).deleteDirectory(coinDir, true);
        } finally {
            jdbcTemplate.execute("ALTER TABLE coin DROP CONSTRAINT test_restore_failure");
        }
    }

    @Test
    void exportCollection_ImageAndDomainData_AreIncludedWithOriginalFileId() throws Exception {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand", period);
        var coin = seedCoin(period, ruler);
        var file = UUID.randomUUID();
        jdbcTemplate.update("UPDATE coin SET photo_file_id = ?, storage_directory_id = ? WHERE id = ?",
                            file, UUID.randomUUID(), coin);
        when(fileApi.getFile(file)).thenReturn(storageItem(file, "coinPhoto", "image/png"));
        var downloaded = Files.write(disk.resolve("download.png"), ImageFixture.bytes());
        when(fileApi.downloadFile(file)).thenReturn(downloaded.toFile());

        var response = status(200, get("/export/json"));
        var json = response.jsonPath();
        assertEquals("fabric-numismatics", json.getString("format"));
        assertEquals(1, json.getInt("version"));
        assertEquals(period.toString(), json.getString("periods[0].id"));
        assertEquals(ruler.toString(), json.getString("rulers[0].id"));
        assertEquals(coin.toString(), json.getString("coins[0].id"));
        assertEquals(file.toString(), json.getString("coins[0].photoFileId"));
        assertFalse(json.getMap("coins[0]").containsKey("storageDirectoryId"));
        assertEquals(1, json.getList("images").size());
        assertEquals(file.toString(), json.getString("images[0].fileId"));
        assertArrayEquals(ImageFixture.bytes(),
                Base64.getDecoder().decode(json.getString("images[0].contentBase64")));
        assertFalse(Files.exists(downloaded));
        assertTrue(response.header("Content-Disposition").contains("numismatics-backup.json"));
    }

    @Test
    void exportCollection_MissingStorageContent_Returns503() {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand", period);
        var coin = seedCoin(period, ruler);
        var file = UUID.randomUUID();
        jdbcTemplate.update("UPDATE coin SET photo_file_id = ? WHERE id = ?", file, coin);
        when(fileApi.getFile(file)).thenThrow(new ResourceAccessException("Storage offline"));

        error(503, get("/export/json"));
    }

    @Test
    void exportCollection_ThenRestore_PreservesDomainSnapshot() {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand", period);
        var coin = seedCoin(period, ruler);
        // Keep a valid default ruler; null-default behavior has its own test.
        jdbcTemplate.update("UPDATE period SET default_ruler = ? WHERE id = ?", ruler, period);
        var exported = status(200, get("/export/json")).asString();
        var originalCoin = status(200, get("/coin/" + coin)).jsonPath().getMap("");

        jdbcTemplate.execute("""
                TRUNCATE TABLE period_coin, ruler_coin, period_ruler, coin, ruler, period CASCADE
                """);
        status(200, api().contentType("application/json").queryParam("dryRun", false)
                          .body(exported).post("/import/json"));
        assertEquals(originalCoin, status(200, get("/coin/" + coin)).jsonPath().getMap(""));
    }

    @Test
    void exportCsv_Filtered_UsesBomQuotedTextAndFormulaProtection() throws Exception {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand", period);
        var coin = seedCoin("Tolar", "Ag", "Praha", 2, money("123.45"),
                            List.of(period), List.of(ruler));
        seedCoin("Krejcar", "Cu", "Praha", 1, null,
                 List.of(period), List.of(ruler));
        jdbcTemplate.update("UPDATE coin SET notes = ? WHERE id = ?",
                            "=SUM(1,2)\n\"quoted\"", coin);

        var response = status(200, api().queryParam("metal", "Ag").get("/export/csv"));
        var csv = response.asString();
        assertTrue(csv.startsWith("\uFEFF"));
        assertTrue(csv.contains("\r\n"));
        assertTrue(response.header("Content-Disposition").contains("numismatics.csv"));

        var format = CSVFormat.DEFAULT.builder()
                .setHeader().setSkipHeaderRecord(true).get();
        try (var parser = CSVParser.parse(csv.substring(1), format)) {
            var records = parser.getRecords();
            assertEquals(1, records.size());
            var record = records.getFirst();
            assertEquals(coin.toString(), record.get("ID"));
            assertEquals("Alpha", record.get("Období"));
            assertEquals("Ferdinand", record.get("Panovník"));
            assertEquals("Ag", record.get("Kov"));
            assertEquals("123.45", record.get("Nákupní_cena_Kč"));
            assertEquals("'=SUM(1,2)\n\"quoted\"", record.get("Poznámka"));
        }
    }

    private UUID directory(String table, UUID id) {
        return jdbcTemplate.queryForObject("SELECT storage_directory_id FROM " + table
                + " WHERE id = ?", UUID.class, id);
    }

    private void stubDirectories(UUID rulerDir, UUID coinDir) {
        when(directoryApi.createDirectory(any(CreateDirectoryRequest.class)))
                .thenAnswer(invocation -> {
                    CreateDirectoryRequest request = invocation.getArgument(0);
                    assertEquals(STORAGE_ROOT, request.getParentId());
                    if (RULER.toString().equals(request.getName())) {
                        return storageItem(rulerDir, request.getName(), null);
                    }
                    assertEquals(COIN.toString(), request.getName());
                    return storageItem(coinDir, request.getName(), null);
                });
        when(directoryApi.getDirectory(coinDir))
                .thenReturn(storageItem(coinDir, COIN.toString(), null));
    }
}
