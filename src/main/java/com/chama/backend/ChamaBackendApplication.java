package com.chama.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Ponto de entrada da aplicação CHAMA Backend com agendamento habilitado para rotinas de retenção. */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class ChamaBackendApplication {

	/** Inicializa o contexto Spring Boot da API REST do CHAMA. */
	public static void main(String[] args) {
		SpringApplication.run(ChamaBackendApplication.class, args);
	}
}
