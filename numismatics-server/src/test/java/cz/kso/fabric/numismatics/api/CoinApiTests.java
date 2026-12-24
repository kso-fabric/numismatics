package cz.kso.fabric.numismatics.api;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CoinApiTests extends ApiTestBase {

    @Test
    void createCoin_ValidRequest_PersistsAllValues() {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand", period);

        var id = created(post("/coin", coinBody(period, ruler)));
        var stored = status(200, get("/coin/" + id));

        ids(stored, "periodIds", period);
        ids(stored, "rulerIds", ruler);
        assertEquals("Tolar", stored.jsonPath().getString("denomination"));
        assertEquals("Ag", stored.jsonPath().getString("metal"));
        assertEquals("Praha", stored.jsonPath().getString("mint"));
        assertEquals(2L, stored.jsonPath().getLong("quantity"));
        assertDecimal(stored, "weight", "28.125");
        assertDecimal(stored, "averageWeight", "28.5");
        assertDecimal(stored, "averageDiameter", "40.25");
        assertDecimal(stored, "purchasePrice", "123.45");
        assertNull(stored.jsonPath().get("photoFileId"));
    }

    @Test
    void createCoin_MultipleIndependentMemberships_PersistsSets() {
        var firstPeriod = seedPeriod("Alpha", 0);
        var secondPeriod = seedPeriod("Beta", 1);
        var firstRuler = seedRuler("Ferdinand", firstPeriod);
        var secondRuler = seedRuler("Leopold");

        var id = created(post("/coin", """
                {"periodIds":%s,"rulerIds":%s,"denomination":"Tolar","metal":"Ag","quantity":0}
                """.formatted(uuidArray(firstPeriod, secondPeriod),
                              uuidArray(firstRuler, secondRuler))));
        var stored = status(200, get("/coin/" + id));
        ids(stored, "periodIds", firstPeriod, secondPeriod);
        ids(stored, "rulerIds", firstRuler, secondRuler);
        assertEquals(0L, stored.jsonPath().getLong("quantity"));
        assertEquals(2L, count("period_coin"));
        assertEquals(2L, count("ruler_coin"));
    }

    @Test
    void createCoin_UnknownPeriod_ReturnsNotFound() {
        var ruler = seedRuler("Ferdinand");
        error(404, post("/coin", coinBody(UUID.randomUUID(), ruler)));
        assertEquals(0L, count("coin"));
    }

    @Test
    void createCoin_UnknownRuler_ReturnsNotFound() {
        var period = seedPeriod("Alpha", 0);
        error(404, post("/coin", coinBody(period, UUID.randomUUID())));
        assertEquals(0L, count("coin"));
    }

    @Test
    void createCoin_EmptyMemberships_ReturnsBadRequest() {
        error(400, post("/coin", """
                {"periodIds":[],"rulerIds":[],"denomination":"Tolar","metal":"Ag","quantity":1}
                """));
        assertEquals(0L, count("coin"));
    }

    @Test
    void updateCoin_ExplicitNullAndOmittedFields_ClearsOnlySuppliedFields() {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand", period);
        var coin = seedCoin("Tolar", "Ag", "Praha", 2L,
                            money("125.50"), List.of(period), List.of(ruler));
        jdbcTemplate.update("UPDATE coin SET notes = ? WHERE id = ?", "Old notes", coin);

        var updated = status(200, patch("/coin/" + coin, """
                {"quantity":0,"notes":null,"purchasePrice":0}
                """));
        assertEquals(0L, updated.jsonPath().getLong("quantity"));
        assertNull(updated.jsonPath().get("notes"));
        assertEquals("Praha", updated.jsonPath().getString("mint"));
        assertDecimal(updated, "purchasePrice", "0");
        ids(updated, "periodIds", period);
        ids(updated, "rulerIds", ruler);
        assertNull(status(200, get("/coin/" + coin)).jsonPath().get("notes"));
    }

    @Test
    void updateCoin_ReplaceMemberships_PersistsNewSets() {
        var p1 = seedPeriod("Alpha", 0);
        var p2 = seedPeriod("Beta", 1);
        var r1 = seedRuler("Ferdinand", p1);
        var r2 = seedRuler("Leopold", p2);
        var coin = seedCoin(p1, r1);

        var updated = status(200, patch("/coin/" + coin, """
                {"periodIds":%s,"rulerIds":%s}
                """.formatted(uuidArray(p2), uuidArray(r1, r2))));
        ids(updated, "periodIds", p2);
        ids(updated, "rulerIds", r1, r2);
        var stored = status(200, get("/coin/" + coin));
        ids(stored, "periodIds", p2);
        ids(stored, "rulerIds", r1, r2);
        assertEquals(1L, count("period_coin"));
        assertEquals(2L, count("ruler_coin"));
    }

    @Test
    void updateCoin_UnknownRuler_RollsBackScalarAndMembershipChanges() {
        var p1 = seedPeriod("Alpha", 0);
        var p2 = seedPeriod("Beta", 1);
        var ruler = seedRuler("Ferdinand", p1);
        var coin = seedCoin(p1, ruler);

        error(404, patch("/coin/" + coin, """
                {"denomination":"Changed","periodIds":%s,"rulerIds":%s}
                """.formatted(uuidArray(p2), uuidArray(UUID.randomUUID()))));

        var stored = status(200, get("/coin/" + coin));
        assertEquals("Tolar", stored.jsonPath().getString("denomination"));
        ids(stored, "periodIds", p1);
        ids(stored, "rulerIds", ruler);
    }

    @Test
    void updateCoin_NullRequiredField_ReturnsBadRequest() {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand", period);
        var coin = seedCoin(period, ruler);

        error(400, patch("/coin/" + coin, """
                {"quantity":null}
                """));
        assertEquals(2L, status(200, get("/coin/" + coin)).jsonPath().getLong("quantity"));
    }

    @Test
    void deleteCoin_KeepsPeriodAndRulerAndDeletesMemberships() {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand", period);
        var coin = seedCoin(period, ruler);

        noContent(api().delete("/coin/" + coin));
        error(404, get("/coin/" + coin));
        assertEquals(0L, count("coin"));
        assertEquals(0L, count("period_coin"));
        assertEquals(0L, count("ruler_coin"));
        assertEquals(1L, count("period"));
        assertEquals(1L, count("ruler"));
    }

    @Test
    void getCoin_UnknownId_ReturnsNotFound() {
        error(404, get("/coin/" + UUID.randomUUID()));
    }
}
