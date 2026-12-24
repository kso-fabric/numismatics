package cz.kso.fabric.numismatics.api;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StatisticsApiTests extends ApiTestBase {

    private void seedCollection() {
        var p1 = seedPeriod("Alpha", 0);
        var p2 = seedPeriod("Beta", 1);
        var r1 = seedRuler("Ferdinand", p1, p2);
        var r2 = seedRuler("Leopold", p2);
        var r3 = seedRuler("Unreferenced", p1);
        jdbcTemplate.update("UPDATE ruler SET portrait_file_id = ? WHERE id = ?",
                            UUID.randomUUID(), r1);
        jdbcTemplate.update("UPDATE ruler SET portrait_file_id = ? WHERE id = ?",
                            UUID.randomUUID(), r3);

        var first = seedCoin("Tolar", "Ag", "Praha", 3, money("120"),
                             List.of(p1, p2), List.of(r1, r2));
        var second = seedCoin("Gros", "Ag", "Kutná Hora", 2, null,
                              List.of(p2), List.of(r1));
        seedCoin("Krejcar", "Cu", null, 0, money("0"),
                 List.of(p1), List.of(r2));

        jdbcTemplate.update("UPDATE coin SET photo_file_id = ? WHERE id = ?",
                            UUID.randomUUID(), first);
        jdbcTemplate.update("UPDATE coin SET mint_mark_file_id = ? WHERE id = ?",
                            UUID.randomUUID(), second);
    }

    @Test
    void getSummary_EmptyCollection_ReturnsZeros() {
        var response = status(200, get("/statistics/summary"));
        var result = response.jsonPath();

        for (var field : List.of("recordCount", "coinCount", "pricedRecordCount",
                                 "rulerCount", "mintCount", "coinPhotoCount",
                                 "rulerPortraitCount", "mintMarkPhotoCount")) {
            assertEquals(0L, result.getLong(field), field);
        }
        assertDecimal(response, "totalPurchasePrice", "0");
    }

    @Test
    void getSummary_MultipleMemberships_CountsCoinOnlyOnce() {
        seedCollection();
        var response = status(200, get("/statistics/summary"));
        var result = response.jsonPath();

        assertEquals(3L, result.getLong("recordCount"));
        assertEquals(5L, result.getLong("coinCount"));
        assertEquals(2L, result.getLong("pricedRecordCount"));
        assertEquals(2L, result.getLong("rulerCount"));
        assertEquals(2L, result.getLong("mintCount"));
        assertEquals(1L, result.getLong("coinPhotoCount"));
        assertEquals(1L, result.getLong("rulerPortraitCount"));
        assertEquals(1L, result.getLong("mintMarkPhotoCount"));
        assertDecimal(response, "totalPurchasePrice", "120");
    }

    @Test
    void getSummary_Filtered_UsesSameCoinPredicates() {
        seedCollection();
        var response = status(200, api().queryParam("metal", "Cu")
                                         .get("/statistics/summary"));
        assertEquals(1L, response.jsonPath().getLong("recordCount"));
        assertEquals(0L, response.jsonPath().getLong("coinCount"));
        assertEquals(1L, response.jsonPath().getLong("pricedRecordCount"));
        assertEquals(1L, response.jsonPath().getLong("rulerCount"));
        assertDecimal(response, "totalPurchasePrice", "0");
    }

    @Test
    void getMetalStatistics_GroupPagination_CountsGroupsNotCoins() {
        seedCollection();
        var response = status(200, api().queryParam("limit", 1)
                                         .get("/statistics/metal"));
        var result = response.jsonPath();
        assertEquals(2L, result.getLong("total"));
        assertEquals(2L, result.getLong("totalPages"));
        assertEquals(0, result.getInt("page"));
        assertEquals(1, result.getInt("limit"));
        assertEquals("Ag", result.getString("items[0].metal"));
        assertEquals(2L, result.getLong("items[0].recordCount"));
        assertEquals(5L, result.getLong("items[0].coinCount"));
        assertEquals(1L, result.getLong("items[0].pricedRecordCount"));
        assertDecimal(response, "items[0].totalPurchasePrice", "120");
        var secondPage = status(200, api().queryParam("limit", 1)
                                           .queryParam("page", 1).get("/statistics/metal"));
        assertEquals("Cu", secondPage.jsonPath().getString("items[0].metal"));
        assertEquals(0L, secondPage.jsonPath().getLong("items[0].coinCount"));
    }

    @Test
    void getMintStatistics_ShareUsesAllGroupsAndNullGroupIsIncluded() {
        seedCollection();
        var first = status(200, api().queryParam("limit", 1).get("/statistics/mint"));
        assertEquals(3L, first.jsonPath().getLong("total"));
        assertEquals(3L, first.jsonPath().getLong("totalPages"));
        assertEquals("Praha", first.jsonPath().getString("items[0].mint"));
        assertDecimal(first, "items[0].sharePercent", "60");

        var second = status(200, api().queryParam("limit", 1)
                                       .queryParam("page", 1).get("/statistics/mint"));
        assertEquals("Kutná Hora", second.jsonPath().getString("items[0].mint"));
        assertDecimal(second, "items[0].sharePercent", "40");

        var last = status(200, api().queryParam("limit", 1)
                                     .queryParam("page", 2).get("/statistics/mint"));
        assertEquals(1, last.jsonPath().getList("items").size());
        assertNull(last.jsonPath().get("items[0].mint"));
        assertDecimal(last, "items[0].sharePercent", "0");
    }

    @Test
    void getMintStatistics_FilteredTotalZero_ShareIsZero() {
        seedCollection();
        var response = status(200, api().queryParam("metal", "Cu")
                                         .get("/statistics/mint"));
        assertEquals(1L, response.jsonPath().getLong("total"));
        assertDecimal(response, "items[0].sharePercent", "0");
    }

    @Test
    void getRulerStatistics_OverlappingAttribution_CountsOncePerRuler() {
        seedCollection();
        var response = status(200, get("/statistics/ruler"));
        var result = response.jsonPath();
        assertEquals(2L, result.getLong("total"));
        assertEquals("Ferdinand", result.getString("items[0].rulerName"));
        assertEquals(2L, result.getLong("items[0].recordCount"));
        assertEquals(5L, result.getLong("items[0].coinCount"));
        assertEquals(1L, result.getLong("items[0].pricedRecordCount"));
        assertDecimal(response, "items[0].averagePurchasePrice", "120");
        assertEquals("Leopold", result.getString("items[1].rulerName"));
        assertEquals(2L, result.getLong("items[1].recordCount"));
        assertEquals(3L, result.getLong("items[1].coinCount"));
        assertDecimal(response, "items[1].averagePurchasePrice", "60");
    }

    @Test
    void getRulerStatistics_NoPricedRecords_AverageIsNull() {
        var period = seedPeriod("Alpha", 0);
        var ruler = seedRuler("Ferdinand", period);
        seedCoin(period, ruler);

        var response = status(200, get("/statistics/ruler"));
        assertNull(response.jsonPath().get("items[0].averagePurchasePrice"));
        assertDecimal(response, "items[0].totalPurchasePrice", "0");
    }

    @Test
    void getMetalStatistics_OutOfRangePage_PreservesGroupCount() {
        seedCollection();
        var response = status(200, api().queryParam("limit", 1)
                                         .queryParam("page", 20).get("/statistics/metal"));
        assertEquals(2L, response.jsonPath().getLong("total"));
        assertEquals(2L, response.jsonPath().getLong("totalPages"));
        assertTrue(response.jsonPath().getList("items").isEmpty());
    }
}
