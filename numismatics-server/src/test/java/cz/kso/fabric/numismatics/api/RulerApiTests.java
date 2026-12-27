package cz.kso.fabric.numismatics.api;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RulerApiTests extends ApiTestBase {

    @Test
    void createRuler_MultiplePeriods_PersistsOneRulerAndMemberships() {
        var first = seedPeriod("Alpha", 0);
        var second = seedPeriod("Beta", 1);

        var id = created(post("/ruler", """
                {"name":"Ferdinand II.","periodIds":%s,
                 "lifeSpan":"1578–1637","reign":"1619–1637","monetaryReform":"Reform"}
                """.formatted(uuidArray(first, second))));

        var response = status(200, get("/ruler/" + id));
        assertEquals("Ferdinand II.", response.jsonPath().getString("name"));
        assertEquals("1578–1637", response.jsonPath().getString("lifeSpan"));
        ids(response, "periodIds", first, second);
        assertEquals(1L, count("ruler"));
        assertEquals(2L, count("period_ruler"));
    }

    @Test
    void createRuler_EmptyPeriods_IsAllowed() {
        var id = created(post("/ruler", """
                {"name":"Unknown issuer","periodIds":[]}
                """));
        ids(status(200, get("/ruler/" + id)), "periodIds");
        assertEquals(0L, count("period_ruler"));
    }

    @Test
    void createRuler_UnknownPeriod_ReturnsNotFoundWithoutInsert() {
        error(404, post("/ruler", """
                {"name":"Unknown membership","periodIds":%s}
                """.formatted(uuidArray(UUID.randomUUID()))));
        assertEquals(0L, count("ruler"));
    }

    @Test
    void listRulers_MultipleMemberships_NoDuplicateRows() {
        var first = seedPeriod("Alpha", 0);
        var second = seedPeriod("Beta", 1);
        var ruler = seedRuler("Ferdinand", first, second);
        seedRuler("Other");

        page(api().queryParam("periodIds", first.toString(), second.toString())
                     .queryParam("name", "FERD").get("/ruler"),
             0, 100, 1, 1, ruler);
    }

    @Test
    void updateRuler_ReplacementMembershipsAndNullableField_UpdatesAtomically() {
        var first = seedPeriod("Alpha", 0);
        var second = seedPeriod("Beta", 1);
        var ruler = seedRuler("Ferdinand", first);
        jdbcTemplate.update("UPDATE ruler SET reign = ? WHERE id = ?", "Old", ruler);

        var response = status(200, patch("/ruler/" + ruler, """
                {"periodIds":%s,"reign":null}
                """.formatted(uuidArray(second))));
        ids(response, "periodIds", second);
        assertNull(response.jsonPath().get("reign"));
        assertEquals("Ferdinand", response.jsonPath().getString("name"));
        ids(status(200, get("/ruler/" + ruler)), "periodIds", second);
    }

    @Test
    void updateRuler_UnknownPeriod_RollsBackOtherChanges() {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand", period);

        error(404, patch("/ruler/" + ruler, """
                {"name":"Changed","periodIds":%s}
                """.formatted(uuidArray(UUID.randomUUID()))));

        var stored = status(200, get("/ruler/" + ruler));
        assertEquals("Ferdinand", stored.jsonPath().getString("name"));
        ids(stored, "periodIds", period);
    }

    @Test
    void updateRuler_RemovesDefaultRulerMembership_ReturnsConflict() {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand", period);
        jdbcTemplate.update("UPDATE period SET default_ruler = ? WHERE id = ?", ruler, period);

        error(409, patch("/ruler/" + ruler, """
                {"periodIds":[]}
                """));
        ids(status(200, get("/ruler/" + ruler)), "periodIds", period);
    }

    @Test
    void deleteRuler_NoCoinReference_DeletesMembershipOnly() {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand", period);

        noContent(api().delete("/ruler/" + ruler));
        error(404, get("/ruler/" + ruler));
        assertEquals(0L, count("period_ruler"));
        assertEquals(1L, count("period"));
    }

    @Test
    void deleteRuler_ReferencedByCoin_ReturnsConflict() {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand", period);
        seedCoin(period, ruler);

        error(409, api().delete("/ruler/" + ruler));
        assertEquals(1L, count("ruler"));
        assertEquals(1L, count("ruler_coin"));
    }
}
