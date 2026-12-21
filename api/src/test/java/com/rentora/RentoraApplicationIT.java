package com.rentora;

import static org.assertj.core.api.Assertions.assertThat;

import com.rentora.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** Boots the whole application against a real Postgres and checks that migrations ran. */
class RentoraApplicationIT extends IntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void appliesFlywayMigrations() {
        Integer applied = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success = true", Integer.class);
        assertThat(applied).isGreaterThanOrEqualTo(1);
    }

    @Test
    void installsCitextExtension() {
        Integer citext = jdbc.queryForObject(
                "select count(*) from pg_extension where extname = 'citext'", Integer.class);
        assertThat(citext).isEqualTo(1);
    }
}
