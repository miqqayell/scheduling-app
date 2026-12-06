package be.store.scheduler.audit;

import be.store.scheduler.rules.StoreSettingsRepository;
import be.store.scheduler.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class SchemaIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    StoreSettingsRepository settings;
    @Autowired
    AuditLogRepository auditLog;

    @Test
    void migrationsSeedSkillsAndDefaultSettings() {
        assertThat(jdbc.queryForList("select code from skill order by id", String.class))
                .containsExactly("OPEN", "CLOSE", "CASH_COUNT", "BAKERY");
        assertThat(settings.current().getDefaultMaxMinutesPerWeek()).isEqualTo(20 * 60);
        assertThat(settings.current().getMinRestMinutes()).isEqualTo(11 * 60);
    }

    @Test
    void auditLogIsAppendOnly() {
        assertThat(auditLog.findByActionOrderByIdAsc(AuditAction.ADMIN_SEEDED)).hasSize(1);

        assertThatThrownBy(() -> jdbc.update("update audit_log set actor_name = 'someone else'"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("delete from audit_log"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");
    }
}
