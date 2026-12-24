package cz.kso.fabric.numismatics.api;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PeriodApiTests extends ApiTestBase {

    @Test
    void createPeriod_ValidRequest_PersistsPeriod() {
        var response = post("/period", """
                {"name":"Habsburkové","shortName":"Habs","defaultMint":"Praha",
                 "defaultMetal":"Ag","defaultNominal":"Tolar","order":5}
                """);
        var id = created(response);

        var stored = status(200, get("/period/" + id)).jsonPath();
        assertEquals("Habsburkové", stored.getString("name"));
        assertEquals("Habs", stored.getString("shortName"));
        assertEquals("Praha", stored.getString("defaultMint"));
        assertEquals("Ag", stored.getString("defaultMetal"));
        assertEquals("Tolar", stored.getString("defaultNominal"));
        assertEquals(5L, stored.getLong("order"));
        assertNull(stored.get("defaultRuler"));
    }

    @Test
    void listPeriods_FilterAndPagination_ReturnsMatchingPeriods() {
        var first = seedPeriod("Alpha", 2);
        var second = seedPeriod("Alpine", 1);
        seedPeriod("Beta", 0);

        page(api().queryParam("name", "AL")
                     .queryParam("sort", "NAME")
                     .queryParam("order", "ASC")
                     .queryParam("limit", 1)
                     .queryParam("page", 0).get("/period"),
             0, 1, 2, 2, first);

        page(api().queryParam("name", "AL")
                     .queryParam("sort", "NAME")
                     .queryParam("order", "ASC")
                     .queryParam("limit", 1)
                     .queryParam("page", 1).get("/period"),
             1, 1, 2, 2, second);
    }

    @Test
    void listPeriods_RulerMembership_MatchesBothPeriods() {
        var first = seedPeriod("Alpha", 0);
        var second = seedPeriod("Beta", 1);
        seedPeriod("Gamma", 2);
        var ruler = seedRuler("Ferdinand", first, second);

        page(api().queryParam("rulerIds", ruler.toString())
                     .queryParam("sort", "NAME").get("/period"),
             0, 100, 2, 1, first, second);
    }

    @Test
    void listPeriods_DefaultRuler_FiltersByUuid() {
        var first = seedPeriod("Alpha", 0);
        seedPeriod("Beta", 1);
        var ruler = seedRuler("Ferdinand", first);
        jdbcTemplate.update("UPDATE period SET default_ruler = ? WHERE id = ?", ruler, first);

        page(api().queryParam("defaultRuler", ruler.toString()).get("/period"),
             0, 100, 1, 1, first);
    }

    @Test
    void updatePeriod_OmittedFieldsAndExplicitNull_PreservesAndClears() {
        var id = seedPeriod("Old name", 3);
        jdbcTemplate.update("UPDATE period SET short_name = ?, default_mint = ? WHERE id = ?",
                            "Old", "Praha", id);

        var updated = status(200, patch("/period/" + id, """
                {"name":"New name","shortName":null}
                """)).jsonPath();

        assertEquals("New name", updated.getString("name"));
        assertNull(updated.get("shortName"));
        assertEquals("Praha", updated.getString("defaultMint"));
        assertEquals(3L, updated.getLong("order"));
        assertNull(status(200, get("/period/" + id)).jsonPath().get("shortName"));
    }

    @Test
    void updatePeriod_DefaultRulerMembership_CanAssignAndClear() {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand", period);

        assertEquals(ruler.toString(), status(200, patch("/period/" + period,
                        """
                        {"defaultRuler":"%s"}
                        """.formatted(ruler))).jsonPath().getString("defaultRuler"));
        assertEquals(ruler, jdbcTemplate.queryForObject(
                "SELECT default_ruler FROM period WHERE id = ?", UUID.class, period));

        assertNull(status(200, patch("/period/" + period,
                """
                {"defaultRuler":null}
                """)).jsonPath().get("defaultRuler"));
    }

    @Test
    void updatePeriod_DefaultRulerWithoutMembership_ReturnsConflict() {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand");

        error(409, patch("/period/" + period,
                """
                {"defaultRuler":"%s"}
                """.formatted(ruler)));
    }

    @Test
    void createPeriod_DuplicateName_ReturnsConflict() {
        seedPeriod("Habsburkové", 1);
        error(409, post("/period", """
                {"name":"HABSBURKOVÉ","order":2}
                """));
        assertEquals(1L, count("period"));
    }

    @Test
    void createPeriod_MissingName_ReturnsBadRequest() {
        error(400, post("/period", """
                {"order":1}
                """));
        assertEquals(0L, count("period"));
    }

    @Test
    void deletePeriod_UnreferencedPeriod_Deletes() {
        var id = seedPeriod("Alpha", 0);
        noContent(api().delete("/period/" + id));
        error(404, get("/period/" + id));
        assertEquals(0L, count("period"));
    }

    @Test
    void deletePeriod_ReferencedByRuler_ReturnsConflict() {
        var period = seedPeriod("Alpha", 0);
        seedRuler("Ferdinand", period);
        error(409, api().delete("/period/" + period));
        assertEquals(1L, count("period"));
    }
}
