package ch.admin.bit.jeap.starter.db.rhos.it;

import com.zaxxer.hikari.HikariDataSource;
import ch.admin.bit.jeap.starter.db.rhos.config.EvictReadOnlyTransaction;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Exercises the starter against a real PostgreSQL instance: it manufactures the exact failure mode
 * a BCP/RHOS failover produces on an already-open connection (SQLSTATE {@code 25006}, by issuing
 * {@code SET TRANSACTION READ ONLY} directly on the backend) and verifies that HikariCP evicts the
 * affected physical connection, so that a subsequent borrow gets a different backend connection.
 */
@SpringBootTest(classes = TestConfig.class)
class ReadOnlyTransactionEvictionIT extends PostgresTestContainerBase {

    @Autowired
    private DataSource dataSource;

    @Test
    void hikariDataSource_hasEvictReadOnlyTransactionRegistered_byDefault() {
        assertThat(dataSource).isInstanceOf(HikariDataSource.class);
        HikariDataSource hikariDataSource = (HikariDataSource) dataSource;

        assertThat(hikariDataSource.getExceptionOverride()).isInstanceOf(EvictReadOnlyTransaction.class);
    }

    @Test
    void connectionThatBecameReadOnly_isEvictedAndNotReusedByPool() throws SQLException {
        long readOnlyBackendPid = triggerReadOnlySqlStateAndCaptureBackendPid();

        // The pool (maximumPoolSize=1) must now hand out a *different* physical connection.
        try (Connection connection = dataSource.getConnection()) {
            long newBackendPid = currentBackendPid(connection);

            assertThat(newBackendPid).isNotEqualTo(readOnlyBackendPid);

            // The new connection must be writable again.
            try (Statement statement = connection.createStatement()) {
                statement.execute("CREATE TABLE IF NOT EXISTS eviction_probe (id INT)");
                statement.execute("INSERT INTO eviction_probe (id) VALUES (1)");
            }
        }
    }

    private long triggerReadOnlySqlStateAndCaptureBackendPid() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            long backendPid = currentBackendPid(connection);

            try (Statement statement = connection.createStatement()) {
                statement.execute("SET SESSION CHARACTERISTICS AS TRANSACTION READ ONLY");
                assertThatThrownBy(() -> statement.execute("CREATE TABLE should_fail (id INT)"))
                        .isInstanceOfSatisfying(SQLException.class,
                                ex -> assertThat(ex.getSQLState()).isEqualTo("25006"));
            }
            return backendPid;
        }
        // Connection is returned to the pool here; HikariCP's exceptionOverride is consulted on the
        // failed statement above and must have flagged it for eviction (MUST_EVICT), so the pool
        // physically closes it instead of pooling it.
    }

    private long currentBackendPid(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             var resultSet = statement.executeQuery("SELECT pg_backend_pid()")) {
            resultSet.next();
            return resultSet.getLong(1);
        }
    }
}
