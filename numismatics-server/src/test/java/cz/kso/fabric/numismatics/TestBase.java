package cz.kso.fabric.numismatics;

import cz.kso.fabric.storage.client.DirectoryApi;
import cz.kso.fabric.storage.client.FileApi;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

import static org.mockito.Mockito.clearInvocations;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class TestBase {

    protected static final UUID STORAGE_ROOT =
            UUID.fromString("00000000-0000-0000-0000-000000000001");

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:17-alpine")
                    .withDatabaseName("fabric_numismatics_test")
                    .withUsername("fabric")
                    .withPassword("fabric");

    static {
        POSTGRES.start();
    }

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    // Mock only the boundary to Fabric Storage, not Numismatics itself.
    @MockitoBean
    protected DirectoryApi directoryApi;

    @MockitoBean
    protected FileApi fileApi;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);

        // Production uses a separate Liquibase connection. Never use it in tests.
        registry.add("spring.liquibase.url", POSTGRES::getJdbcUrl);
        registry.add("spring.liquibase.user", POSTGRES::getUsername);
        registry.add("spring.liquibase.password", POSTGRES::getPassword);
        registry.add("cz.kso.fabric.numismatics.storage.directory-id",
                     STORAGE_ROOT::toString);
    }

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.execute("""
                TRUNCATE TABLE period_coin, ruler_coin, period_ruler,
                               coin, ruler, period
                RESTART IDENTITY CASCADE
                """);

        // StorageConfiguration invokes the mocked directory during startup.
        clearInvocations(directoryApi, fileApi);
    }
}
