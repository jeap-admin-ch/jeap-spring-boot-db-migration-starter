package ch.admin.bit.jeap.starter.db.rhos.it;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Platform scenario against a real primary/standby cluster: the pool holds a connection to a node
 * that is read-only, then the service endpoint is switched to the primary. With the starter, the
 * first 25006 evicts the stale connection and the pool recovers on the primary.
 * <p>
 * Counterpart: {@link StaleReadOnlyConnectionWithoutStarterIT} shows the same scenario without it.
 */
@SpringBootTest(classes = TestConfig.class)
class StaleReadOnlyConnectionWithStarterIT extends PrimaryStandbyClusterBase {

    @Autowired
    private DataSource dataSource;

    @Test
    void staleReadOnlyConnection_isEvicted_andPoolRecoversOnPrimary() throws SQLException {
        long staleBackendPid;
        try (Connection connection = dataSource.getConnection()) {
            assertThat(isInRecovery(connection)).as("connected to read-only node").isTrue();
            staleBackendPid = backendPid(connection);
            assertThat(tryWrite(connection)).isEqualTo("25006");
        }

        routeEndpointToPrimary();

        try (Connection connection = dataSource.getConnection()) {
            assertThat(backendPid(connection)).as("new physical connection").isNotEqualTo(staleBackendPid);
            assertThat(isInRecovery(connection)).as("connected to primary").isFalse();
            assertThat(tryWrite(connection)).as("write succeeds again").isNull();
        }
    }
}
