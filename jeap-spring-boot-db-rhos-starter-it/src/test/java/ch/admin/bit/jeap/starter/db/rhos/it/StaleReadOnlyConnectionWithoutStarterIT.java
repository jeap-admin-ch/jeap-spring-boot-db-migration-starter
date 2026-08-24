package ch.admin.bit.jeap.starter.db.rhos.it;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Demonstrates the problem the starter solves: without the eviction override, a pooled connection
 * that is attached to a read-only node is never closed by anyone. After the endpoint is re-pointed
 * to the primary, the pool keeps handing out the stale connection and every write fails with
 * SQLSTATE 25006 (no 57P01 / TCP reset that HikariCP would detect on its own).
 */
@SpringBootTest(classes = TestConfig.class,
        properties = "database-rhos.read-only-transaction-eviction-enabled=false")
class StaleReadOnlyConnectionWithoutStarterIT extends PrimaryStandbyClusterBase {

    @Autowired
    private DataSource dataSource;

    @Test
    void staleReadOnlyConnection_staysInPool_andEveryWriteKeepsFailing() throws SQLException {
        long staleBackendPid;
        try (Connection connection = dataSource.getConnection()) {
            assertThat(isInRecovery(connection)).isTrue();
            staleBackendPid = backendPid(connection);
            assertThat(tryWrite(connection)).isEqualTo("25006");
        }

        routeEndpointToPrimary();

        for (int i = 0; i < 5; i++) {
            try (Connection connection = dataSource.getConnection()) {
                assertThat(backendPid(connection)).as("same stale connection").isEqualTo(staleBackendPid);
                assertThat(tryWrite(connection)).as("write #" + i).isEqualTo("25006");
            }
        }
    }
}
