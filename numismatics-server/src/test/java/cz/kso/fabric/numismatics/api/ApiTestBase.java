package cz.kso.fabric.numismatics.api;

import cz.kso.fabric.numismatics.TestBase;
import cz.kso.fabric.storage.client.model.ItemDTO;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.*;

abstract class ApiTestBase extends TestBase {

    @LocalServerPort
    int port;

    RequestSpecification api() {
        return given().baseUri("http://localhost")
                .port(port)
                .basePath("/numismatics-api/v1");
    }

    Response status(int expected, Response response) {
        assertEquals(expected, response.statusCode(), response.asString());
        return response;
    }

    void error(int expected, Response response) {
        var json = status(expected, response).jsonPath();
        assertEquals(expected, json.getInt("status"));
        assertNotNull(json.getString("title"));
        assertNotNull(json.getString("detail"));
    }

    void noContent(Response response) {
        assertEquals(0, status(204, response).asByteArray().length);
    }

    Response get(String path) {
        return api().get(path);
    }

    Response post(String path, String json) {
        return api().contentType("application/json").body(json).post(path);
    }

    Response patch(String path, String json) {
        return api().contentType("application/json").body(json).patch(path);
    }

    UUID created(Response response) {
        var json = status(201, response).jsonPath();
        var id = UUID.fromString(json.getString("id"));
        assertNotNull(OffsetDateTime.parse(json.getString("createdAt")));
        assertNotNull(OffsetDateTime.parse(json.getString("updatedAt")));
        return id;
    }

    void page(Response response, int page, int limit, long total, long pages,
              UUID... expectedIds) {
        var json = status(200, response).jsonPath();
        assertEquals(page, json.getInt("page"));
        assertEquals(limit, json.getInt("limit"));
        assertEquals(total, json.getLong("total"));
        assertEquals(pages, json.getLong("totalPages"));
        assertEquals(Arrays.stream(expectedIds).map(UUID::toString).toList(),
                     json.getList("items.id", String.class));
    }

    void ids(Response response, String path, UUID... expected) {
        assertEquals(Arrays.stream(expected).map(UUID::toString)
                           .collect(Collectors.toSet()),
                     Set.copyOf(response.jsonPath().getList(path, String.class)));
    }

    static String uuidArray(UUID... ids) {
        return Arrays.stream(ids)
                .map(id -> "\"" + id + "\"")
                .collect(Collectors.joining(",", "[", "]"));
    }

    String coinBody(UUID period, UUID ruler) {
        return """
                {
                  "periodIds": %s,
                  "rulerIds": %s,
                  "denomination": "Tolar",
                  "metal": "Ag",
                  "mint": "Praha",
                  "quantity": 2,
                  "weight": 28.125,
                  "averageWeight": 28.5,
                  "averageDiameter": 40.25,
                  "purchasePrice": 123.45,
                  "notes": "Original"
                }
                """.formatted(uuidArray(period), uuidArray(ruler));
    }

    // SQL fixtures intentionally bypass the API under test. Failures in create
    // endpoints must not prevent filter, statistics or backup tests from running.
    UUID seedPeriod(String name, long order) {
        var id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO period (id, name, "order") VALUES (?, ?, ?)
                """, id, name, order);
        return id;
    }

    UUID seedRuler(String name, UUID... periods) {
        var id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO ruler (id, name) VALUES (?, ?)", id, name);

        for (var period : periods) {
            jdbcTemplate.update("""
                    INSERT INTO period_ruler (period_id, ruler_id) VALUES (?, ?)
                    """, period, id);
        }

        return id;
    }

    UUID seedCoin(String denomination, String metal, String mint, long quantity,
                  BigDecimal price, List<UUID> periods, List<UUID> rulers) {
        var id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO coin (id, denomination, metal, mint, quantity, purchase_price)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, denomination, metal, mint, quantity, price);

        for (var period : periods) {
            jdbcTemplate.update("""
                    INSERT INTO period_coin (period_id, coin_id) VALUES (?, ?)
                    """, period, id);
        }

        for (var ruler : rulers) {
            jdbcTemplate.update("""
                    INSERT INTO ruler_coin (ruler_id, coin_id) VALUES (?, ?)
                    """, ruler, id);
        }

        return id;
    }

    UUID seedCoin(UUID period, UUID ruler) {
        return seedCoin("Tolar", "Ag", "Praha", 2L, null,
                        List.of(period), List.of(ruler));
    }

    long count(String table) {
        // Only hard-coded test table names are passed to this helper.
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }

    static ItemDTO storageItem(UUID id, String name, String contentType) {
        var item = new ItemDTO();
        item.setId(id);
        item.setName(name);
        item.setContentType(contentType);
        return item;
    }

    static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    void assertDecimal(Response response, String path, String expected) {
        var actual = response.jsonPath().getString(path);
        assertNotNull(actual, path);
        assertEquals(0, new BigDecimal(expected).compareTo(new BigDecimal(actual)), path);
    }
}
