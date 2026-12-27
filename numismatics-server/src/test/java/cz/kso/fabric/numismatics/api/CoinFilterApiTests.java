package cz.kso.fabric.numismatics.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

class CoinFilterApiTests extends ApiTestBase {

    private UUID p1;
    private UUID p2;
    private UUID r1;
    private UUID r2;
    private UUID first;
    private UUID second;
    private UUID third;

    @BeforeEach
    void seedCollection() {
        p1 = seedPeriod("Alpha", 0);
        p2 = seedPeriod("Beta", 1);
        r1 = seedRuler("Ferdinand", p1, p2);
        r2 = seedRuler("Leopold", p2);

        first = seedCoin("A Tolar", "Ag", "Praha", 3, money("100"),
                         List.of(p1, p2), List.of(r1, r2));
        second = seedCoin("B Tolar", "Ag", "Kutná Hora", 2, null,
                          List.of(p2), List.of(r1));
        third = seedCoin("C Krejcar", "Cu", null, 0, money("0"),
                         List.of(p1), List.of(r2));

        jdbcTemplate.update("""
                UPDATE coin SET notes = ?, weight = ?, average_weight = ?,
                                photo_file_id = ?, mint_mark_file_id = ?
                WHERE id = ?
                """, "Reference %_ rare", money("28.5"), money("29"),
                            UUID.randomUUID(), UUID.randomUUID(), first);
        jdbcTemplate.update("UPDATE coin SET notes = ?, weight = ? WHERE id = ?",
                            "Reference XX rare", money("25"), second);
    }

    @Test
    void listCoins_MultiplePeriodIds_DoesNotMultiplyRows() {
        page(api().queryParam("periodIds", p1.toString(), p2.toString())
                     .queryParam("sort", "DENOMINATION").get("/coin"),
             0, 100, 3, 1, first, second, third);
    }

    @Test
    void listCoins_RulerIds_MatchesAnyAndDoesNotMultiplyRows() {
        page(api().queryParam("rulerIds", r1.toString(), r2.toString())
                     .queryParam("sort", "DENOMINATION").get("/coin"),
             0, 100, 3, 1, first, second, third);
    }

    @Test
    void listCoins_RulerName_CaseInsensitiveSubstring() {
        page(api().queryParam("rulerName", "FERD")
                     .queryParam("sort", "DENOMINATION").get("/coin"),
             0, 100, 2, 1, first, second);
    }

    @Test
    void listCoins_CombinedFilters_UsesAndSemantics() {
        page(api().queryParam("periodIds", p2.toString())
                     .queryParam("metal", "ag")
                     .queryParam("mint", "PRAHA")
                     .queryParam("minQuantity", 3).get("/coin"),
             0, 100, 1, 1, first);
    }

    @Test
    void listCoins_LiteralWildcards_AreEscaped() {
        page(api().queryParam("notes", "%_").get("/coin"),
             0, 100, 1, 1, first);
    }

    @Test
    void listCoins_PricePresence_ZeroIsNotUnknown() {
        page(api().queryParam("hasPrice", true)
                     .queryParam("sort", "DENOMINATION").get("/coin"),
             0, 100, 2, 1, first, third);
        page(api().queryParam("hasPrice", false).get("/coin"),
             0, 100, 1, 1, second);
    }

    @Test
    void listCoins_MediaPresence_MatchesBothFlags() {
        page(api().queryParam("hasPhoto", true)
                     .queryParam("hasMintMarkPhoto", true).get("/coin"),
             0, 100, 1, 1, first);
    }

    @Test
    void listCoins_WeightRange_BoundsAreInclusive() {
        page(api().queryParam("minWeight", "28.5")
                     .queryParam("maxWeight", "28.5").get("/coin"),
             0, 100, 1, 1, first);
    }

    @Test
    void listCoins_InvalidRange_ReturnsBadRequest() {
        error(400, api().queryParam("minWeight", "30")
                        .queryParam("maxWeight", "20").get("/coin"));
    }

    @Test
    void listCoins_Search_RulerNamesAreIncluded() {
        page(api().queryParam("search", "LEOPOLD")
                     .queryParam("sort", "DENOMINATION").get("/coin"),
             0, 100, 2, 1, first, third);
    }

    @Test
    void listCoins_SortByPeriodName_UsesFirstLinkedNameAndStableTieBreaker() {
        var sameKey = java.util.stream.Stream.of(first, third)
                .sorted(java.util.Comparator.comparing(UUID::toString)).toList();
        page(api().queryParam("sort", "PERIOD_NAME")
                     .queryParam("order", "ASC").get("/coin"),
             0, 100, 3, 1, sameKey.get(0), sameKey.get(1), second);
    }

    @Test
    void listCoins_SortByRulerName_UsesFirstLinkedNameAndStableTieBreaker() {
        var sameKey = java.util.stream.Stream.of(first, second)
                .sorted(java.util.Comparator.comparing(UUID::toString)).toList();
        page(api().queryParam("sort", "RULER_NAME")
                     .queryParam("order", "ASC").get("/coin"),
             0, 100, 3, 1, sameKey.get(0), sameKey.get(1), third);
    }

    @Test
    void listCoins_SortAndPaging_PreservesTotalOnOutOfRangePage() {
        page(api().queryParam("sort", "DENOMINATION")
                     .queryParam("order", "DESC").queryParam("limit", 2)
                     .queryParam("page", 0).get("/coin"),
             0, 2, 3, 2, third, second);
        page(api().queryParam("sort", "DENOMINATION")
                     .queryParam("order", "DESC").queryParam("limit", 2)
                     .queryParam("page", 1).get("/coin"),
             1, 2, 3, 2, first);
        page(api().queryParam("sort", "DENOMINATION")
                     .queryParam("order", "DESC").queryParam("limit", 2)
                     .queryParam("page", 2).get("/coin"),
             2, 2, 3, 2);
    }
}
