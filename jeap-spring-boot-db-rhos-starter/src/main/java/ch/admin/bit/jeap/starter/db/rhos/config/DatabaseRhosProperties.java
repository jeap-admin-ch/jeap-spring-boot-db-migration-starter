package ch.admin.bit.jeap.starter.db.rhos.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "database-rhos")
public class DatabaseRhosProperties {

    /**
     * Whether HikariCP data sources are automatically configured to evict connections that turned
     * read-only after a PostgreSQL BCP/RHOS failover or switchover (SQLSTATE {@code 25006}).
     * Enabled by default; set to {@code false} to disable the automatic wiring, e.g. to install a
     * custom {@code SQLExceptionOverride} instead.
     */
    private boolean readOnlyTransactionEvictionEnabled = true;
}
