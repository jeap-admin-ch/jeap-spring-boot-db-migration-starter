package ch.admin.bit.jeap.starter.db.rhos.config;

import com.zaxxer.hikari.SQLExceptionOverride;

import java.sql.SQLException;

/**
 * Detects PostgreSQL SQLSTATE {@code 25006} ("read_only_sql_transaction"), which a BCP/RHOS
 * PostgreSQL cluster returns on a connection that survived a failover or switchover but now
 * points at a read-only replica. HikariCP calls {@link #adjudicate(SQLException)} for every
 * {@link SQLException} thrown on a pooled connection; returning {@link SQLExceptionOverride.Override#MUST_EVICT}
 * forces the pool to close and discard that connection instead of handing it out again, so the
 * next borrow gets a fresh connection to the (new) primary.
 * <p>
 * Registered automatically for every auto-configured {@code HikariDataSource} by
 * {@link DatabaseRhosAutoConfiguration}; see that class for how it is wired up and how to opt out.
 */
public final class EvictReadOnlyTransaction implements SQLExceptionOverride {

    private static final String READ_ONLY_SQL_TRANSACTION = "25006";

    // The nested SQLExceptionOverride.Override enum shadows java.lang.Override, so the
    // annotation must be fully qualified here.
    @java.lang.Override
    public Override adjudicate(SQLException ex) {
        if (hasSqlState(ex, READ_ONLY_SQL_TRANSACTION)) {
            return Override.MUST_EVICT;
        }
        return Override.CONTINUE_EVICT;
    }

    /**
     * Walks the chained {@link SQLException#getNextException()} list because a driver may report
     * the relevant SQLSTATE on a chained exception rather than on the one HikariCP passes in
     * directly.
     */
    private static boolean hasSqlState(SQLException ex, String sqlState) {
        for (SQLException current = ex; current != null; current = current.getNextException()) {
            if (sqlState.equals(current.getSQLState())) {
                return true;
            }
        }
        return false;
    }
}
