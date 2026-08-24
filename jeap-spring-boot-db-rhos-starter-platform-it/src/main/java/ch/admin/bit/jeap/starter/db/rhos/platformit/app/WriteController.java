package ch.admin.bit.jeap.starter.db.rhos.platformit.app;

import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;

/**
 * Minimal service doing one write per request, like any service behind the PostgreSQL endpoint.
 * Returns 200 on success or 503 with the SQLSTATE of the failure as body.
 */
@RestController
class WriteController {

    private final JdbcTemplate jdbcTemplate;

    WriteController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostMapping("/write")
    ResponseEntity<String> write() {
        try {
            jdbcTemplate.update("INSERT INTO probe (written_at) VALUES (now())");
            return ResponseEntity.ok("ok");
        } catch (RuntimeException e) {
            return ResponseEntity.status(503).body(sqlState(e));
        }
    }

    private static String sqlState(Throwable throwable) {
        for (Throwable t = throwable; t != null; t = t.getCause()) {
            if (t instanceof SQLException sqlException && sqlException.getSQLState() != null) {
                return sqlException.getSQLState();
            }
        }
        return "unknown";
    }
}
