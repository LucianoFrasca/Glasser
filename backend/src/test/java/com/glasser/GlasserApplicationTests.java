package com.glasser;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Levanta el contexto completo: Flyway aplica V1 y Hibernate valida el esquema (ddl-auto=validate). */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class GlasserApplicationTests {

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void contextoArrancaYFlywayAplicaLaV1() {
		Integer aplicadas = jdbc.queryForObject(
				"SELECT count(*) FROM flyway_schema_history WHERE version = '1' AND success", Integer.class);
		assertThat(aplicadas).isEqualTo(1);
	}
}
