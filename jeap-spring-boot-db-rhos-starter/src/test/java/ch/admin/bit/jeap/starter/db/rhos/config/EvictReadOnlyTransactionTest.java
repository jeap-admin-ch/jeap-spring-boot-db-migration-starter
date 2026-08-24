package ch.admin.bit.jeap.starter.db.rhos.config;

import com.zaxxer.hikari.SQLExceptionOverride;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class EvictReadOnlyTransactionTest {

    private final EvictReadOnlyTransaction override = new EvictReadOnlyTransaction();

    @Test
    void adjudicate_readOnlySqlState_mustEvict() {
        SQLException ex = new SQLException("cannot execute INSERT in a read-only transaction", "25006");

        assertThat(override.adjudicate(ex)).isEqualTo(SQLExceptionOverride.Override.MUST_EVICT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"08006", "40001", "23505"})
    void adjudicate_otherSqlState_continueEvict(String sqlState) {
        SQLException ex = new SQLException("some other error", sqlState);

        assertThat(override.adjudicate(ex)).isEqualTo(SQLExceptionOverride.Override.CONTINUE_EVICT);
    }

    @Test
    void adjudicate_noSqlState_continueEvict() {
        SQLException ex = new SQLException("no sql state");

        assertThat(override.adjudicate(ex)).isEqualTo(SQLExceptionOverride.Override.CONTINUE_EVICT);
    }

    @Test
    void adjudicate_readOnlySqlStateOnChainedException_mustEvict() {
        SQLException outer = new SQLException("wrapping error", "08006");
        SQLException chained = new SQLException("cannot execute INSERT in a read-only transaction", "25006");
        outer.setNextException(chained);

        assertThat(override.adjudicate(outer)).isEqualTo(SQLExceptionOverride.Override.MUST_EVICT);
    }

    @Test
    void adjudicate_readOnlySqlStateDeepInChain_mustEvict() {
        SQLException first = new SQLException("first", "08006");
        SQLException second = new SQLException("second", "40001");
        SQLException third = new SQLException("third", "25006");
        first.setNextException(second);
        second.setNextException(third);

        assertThat(override.adjudicate(first)).isEqualTo(SQLExceptionOverride.Override.MUST_EVICT);
    }
}
