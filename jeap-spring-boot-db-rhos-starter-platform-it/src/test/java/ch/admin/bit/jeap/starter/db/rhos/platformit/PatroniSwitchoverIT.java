package ch.admin.bit.jeap.starter.db.rhos.platformit;

import ch.admin.bit.jeap.jme.test.BootServiceSpringIntegrationTestBase;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Runs two instances of the same service against a real Patroni cluster (Spilo, as on BCP) behind an
 * HAProxy primary endpoint. One instance has the starter's read-only eviction enabled, the other has it
 * disabled. Then a Patroni switchover is performed.
 * <p>
 * The demoted node restarts as a replica and the endpoint still points to it until the "operator" updates
 * it (HAProxy reload). Connections opened in that window are read-only: every write fails with SQLSTATE
 * 25006. Once the endpoint is updated, the instance with the starter recovers while the instance without
 * it keeps its stale read-only connection.
 */
class PatroniSwitchoverIT extends BootServiceSpringIntegrationTestBase {

    private static final String MODULE = "jeap-spring-boot-db-rhos-starter-platform-it";
    // On CI (Jenkins), the build container shares a Docker network with the compose services and addresses them
    // by service name; locally, the services are reached through the ports published on localhost.
    private static final boolean CI = System.getenv("CI") != null;
    private static final String PATRONI_1 = CI ? "http://patroni1:8008" : "http://localhost:58008";
    private static final String PATRONI_2 = CI ? "http://patroni2:8008" : "http://localhost:58009";
    private static final String ENDPOINT_HOST = CI ? "haproxy" : "localhost";
    private static final int ENDPOINT_PORT = CI ? 5000 : 55432;
    private static final List<String> COMPOSE_FILES = CI
            ? List.of("docker/docker-compose.yml", "docker/docker-compose-ci.yml")
            : List.of("docker/docker-compose.yml");

    private static final List<Integer> PORTS = reserveFreePorts(2);
    private static final String WITH_STARTER_URL = "http://localhost:" + PORTS.get(0);
    private static final String WITHOUT_STARTER_URL = "http://localhost:" + PORTS.get(1);

    @BeforeAll
    static void startClusterAndServices() throws Exception {
        waitForHealthyCluster();
        updateEndpoint(leader());
        waitForEndpointRoutedToPrimary();
        startService(MODULE, WITH_STARTER_URL, Map.of(
                "server.port", String.valueOf(PORTS.get(0))));
        startService(MODULE, WITHOUT_STARTER_URL, Map.of(
                "server.port", String.valueOf(PORTS.get(1)),
                "database-rhos.read-only-transaction-eviction-enabled", "false"));
    }

    @Test
    void afterSwitchover_serviceWithStarterRecovers_serviceWithoutStarterKeepsReadOnlyConnection() throws Exception {
        assertThat(write(WITH_STARTER_URL)).isEqualTo("ok");
        assertThat(write(WITHOUT_STARTER_URL)).isEqualTo("ok");

        String oldLeader = leader();
        String newLeader = oldLeader.equals("patroni1") ? "patroni2" : "patroni1";
        switchover(oldLeader, newLeader);

        // The old primary is now a replica, but the endpoint has not been updated yet: both services
        // reconnect to it and every write is rejected as read-only.
        await().atMost(Duration.ofSeconds(60)).pollInterval(Duration.ofMillis(250))
                .untilAsserted(() -> assertThat(write(WITH_STARTER_URL)).isEqualTo("25006"));
        await().atMost(Duration.ofSeconds(60)).pollInterval(Duration.ofMillis(250))
                .untilAsserted(() -> assertThat(write(WITHOUT_STARTER_URL)).isEqualTo("25006"));

        // The operator updates the service endpoint to the new primary.
        updateEndpoint(newLeader);

        // With the starter, the read-only connection was evicted and the service writes to the new primary.
        await().atMost(Duration.ofSeconds(60)).pollInterval(Duration.ofMillis(500))
                .untilAsserted(() -> assertThat(write(WITH_STARTER_URL)).isEqualTo("ok"));

        // Without the starter, the endpoint is healthy again, but the pool keeps the stale connection.
        for (int i = 0; i < 5; i++) {
            assertThat(write(WITHOUT_STARTER_URL)).as("write #%d without starter", i).isEqualTo("25006");
            Thread.sleep(500);
        }
    }

    private static String write(String baseUrl) {
        var response = given().baseUri(baseUrl).post("/write").then().extract();
        return response.statusCode() == 200 ? response.asString() : response.asString().trim();
    }

    private static void waitForHealthyCluster() {
        await().atMost(Duration.ofMinutes(3)).pollInterval(Duration.ofSeconds(2)).ignoreExceptions().until(() -> {
            List<Map<String, Object>> members = JsonPath.read(given().get(PATRONI_1 + "/cluster").asString(), "$.members");
            return members.size() == 2
                    && members.stream().anyMatch(m -> "leader".equals(m.get("role")) && "running".equals(m.get("state")))
                    && members.stream().anyMatch(m -> "replica".equals(m.get("role")) && "streaming".equals(m.get("state")));
        });
    }

    /**
     * Waits until the endpoint reliably routes to the primary: after an HAProxy reload, the old process may briefly still serve
     * new connections, so require a few consecutive connections to hit a primary.
     */
    private static void waitForEndpointRoutedToPrimary() {
        int[] consecutive = {0};
        await().atMost(Duration.ofSeconds(60)).pollInterval(Duration.ofMillis(500)).until(() -> {
            try (Connection connection = DriverManager.getConnection(
                    "jdbc:postgresql://" + ENDPOINT_HOST + ":" + ENDPOINT_PORT + "/postgres", "postgres", "postgres");
                 var statement = connection.createStatement();
                 var resultSet = statement.executeQuery("SELECT pg_is_in_recovery()")) {
                resultSet.next();
                consecutive[0] = resultSet.getBoolean(1) ? 0 : consecutive[0] + 1;
            } catch (SQLException e) {
                consecutive[0] = 0;
            }
            return consecutive[0] >= 3;
        });
    }

    private static String leader() {
        List<String> leaders = JsonPath.read(given().get(PATRONI_1 + "/cluster").asString(),
                "$.members[?(@.role=='leader')].name");
        return leaders.getFirst();
    }

    private static void switchover(String leader, String candidate) {
        String restApi = leader.equals("patroni1") ? PATRONI_1 : PATRONI_2;
        given().baseUri(restApi)
                .contentType("application/json")
                .body(Map.of("leader", leader, "candidate", candidate))
                .post("/switchover")
                .then().statusCode(200);
        // wait until the old leader has been demoted and restarted as a streaming replica
        await().atMost(Duration.ofSeconds(60)).pollInterval(Duration.ofMillis(500)).ignoreExceptions().until(() -> {
            String json = given().get(restApiOf(candidate) + "/cluster").asString();
            List<String> roles = JsonPath.read(json, "$.members[?(@.name=='" + leader + "')].role");
            List<String> states = JsonPath.read(json, "$.members[?(@.name=='" + leader + "')].state");
            return roles.contains("replica") && states.contains("streaming");
        });
    }

    private static String restApiOf(String node) {
        return node.equals("patroni1") ? PATRONI_1 : PATRONI_2;
    }

    /** The "operator" re-points the HAProxy service endpoint to the given node; established sessions are kept. */
    private static void updateEndpoint(String node) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of("docker", "compose"));
        COMPOSE_FILES.forEach(file -> command.addAll(List.of("-f", file)));
        command.addAll(List.of("exec", "-T", "haproxy", "sh", "-c",
                "sed -i 's/^    server primary .*/    server primary " + node + ":5432/' /tmp/haproxy.cfg && kill -USR2 1"));
        Process process = new ProcessBuilder(command).inheritIO().start();
        assertThat(process.waitFor()).isZero();
    }
}
