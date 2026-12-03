package com.chama.backend;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

/** Valida que o contexto completo (Spring, Flyway, JPA e Security) inicializa sem erros. */
@SpringBootTest
@ActiveProfiles("test")
class ChamaBackendApplicationTests {

	/** Garante que o ApplicationContext sobe com todos os beans, migrações Flyway e validação JPA. */
	@Test
	void contextLoads(ApplicationContext applicationContext) {
		assertThat(applicationContext).isNotNull();
	}
}
