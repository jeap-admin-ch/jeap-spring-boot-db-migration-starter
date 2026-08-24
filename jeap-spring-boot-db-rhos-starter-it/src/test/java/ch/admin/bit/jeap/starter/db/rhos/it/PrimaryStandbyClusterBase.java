package ch.admin.bit.jeap.starter.db.rhos.it;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * A real two-node PostgreSQL cluster (primary + streaming-replication hot standby) behind a
 * switchable endpoint, to reproduce the platform situation behind SQLSTATE {@code 25006}:
 * <p>
 * The application's pooled connection is attached to a node that is <em>read-only</em> (a hot
 * standby, i.e. what a demoted primary / not-yet-promoted replica looks like), while the service
 * endpoint is later re-pointed to the real primary. The pooled connection survives the re-routing
 * (no {@code 57P01}, no TCP reset) and keeps failing every write with {@code 25006}.
 * <p>
 * The containers and the proxy are shared by all subclasses (started once per JVM, cleaned up by Ryuk).
 */
abstract class PrimaryStandbyClusterBase {

    private static final DockerImageName POSTGRES_IMAGE = DockerImageName.parse("postgres:17-alpine");
    private static final String PRIMARY_ALIAS = "pg-primary";

    static final PostgreSQLContainer PRIMARY;
    static final GenericContainer<?> STANDBY;
    static final SwitchableTcpProxy ENDPOINT;

    static {
        Network network = Network.newNetwork();

        PRIMARY = new PostgreSQLContainer(POSTGRES_IMAGE)
                .withDatabaseName("test")
                .withUsername("test")
                .withPassword("test")
                .withNetwork(network)
                .withNetworkAliases(PRIMARY_ALIAS)
                // allow streaming replication connections from the standby
                .withCopyToContainer(Transferable.of(
                                "#!/bin/sh\necho 'host replication all all scram-sha-256' >> \"$PGDATA/pg_hba.conf\"\n", 0755),
                        "/docker-entrypoint-initdb.d/10-replication.sh");
        PRIMARY.start();

        STANDBY = new GenericContainer<>(POSTGRES_IMAGE)
                .withNetwork(network)
                .withEnv("PGPASSWORD", "test")
                .withCreateContainerCmdModifier(cmd -> cmd
                        .withUser("postgres")
                        .withEntrypoint("sh", "-c",
                                "until pg_basebackup -h " + PRIMARY_ALIAS + " -U test -D \"$PGDATA\" -R -X stream; do sleep 1; done; "
                                        + "chmod 700 \"$PGDATA\"; exec postgres -c hot_standby=on"))
                .withExposedPorts(5432)
                .waitingFor(Wait.forLogMessage(".*database system is ready to accept read-only connections.*", 1));
        STANDBY.start();

        try {
            ENDPOINT = new SwitchableTcpProxy(STANDBY.getHost(), STANDBY.getMappedPort(5432));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> {
            // Every new application context starts out in the stale state: the endpoint still
            // points to the read-only node when the pool opens its first connection.
            routeEndpointToStandby();
            return "jdbc:postgresql://localhost:" + ENDPOINT.getPort() + "/test";
        });
        registry.add("spring.datasource.username", PRIMARY::getUsername);
        registry.add("spring.datasource.password", PRIMARY::getPassword);
    }

    /** The "operator" has not yet updated the endpoint: new connections land on the read-only node. */
    static void routeEndpointToStandby() {
        ENDPOINT.routeTo(STANDBY.getHost(), STANDBY.getMappedPort(5432));
    }

    /** The operator re-points the service endpoint to the primary: only new connections follow. */
    static void routeEndpointToPrimary() {
        ENDPOINT.routeTo(PRIMARY.getHost(), PRIMARY.getMappedPort(5432));
    }

    static long backendPid(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT pg_backend_pid()")) {
            resultSet.next();
            return resultSet.getLong(1);
        }
    }

    static boolean isInRecovery(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT pg_is_in_recovery()")) {
            resultSet.next();
            return resultSet.getBoolean(1);
        }
    }

    /** Attempts a write; returns the SQLSTATE of the failure, or {@code null} if the write succeeded. */
    static String tryWrite(Connection connection) {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS failover_probe (id INT)");
            statement.execute("INSERT INTO failover_probe (id) VALUES (1)");
            return null;
        } catch (SQLException e) {
            return e.getSQLState();
        }
    }
}
