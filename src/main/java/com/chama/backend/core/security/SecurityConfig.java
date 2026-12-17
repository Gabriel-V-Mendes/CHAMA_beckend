package com.chama.backend.core.security;

import com.chama.backend.core.config.AppSecurityProperties;
import com.chama.backend.core.exception.ApiErrorResponse;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer.FrameOptionsConfig;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

/** Configuração central de segurança HTTP, CORS, headers OWASP, BCrypt e JWT stateless. */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

	private final AppSecurityProperties properties;
	private final JsonMapper jsonMapper;

	public SecurityConfig(AppSecurityProperties properties, JsonMapper jsonMapper) {
		this.properties = properties;
		this.jsonMapper = jsonMapper;
	}

	/**
	 * Cadeia dedicada para OpenAPI / Swagger UI (/swagger-ui/**, /swagger-ui.html, /v3/api-docs/**),
	 * liberada via permitAll() enquanto springdoc.api-docs.enabled não for explicitamente false.
	 */
	@Bean
	@Order(1)
	@ConditionalOnProperty(
			name = "springdoc.api-docs.enabled",
			havingValue = "true",
			matchIfMissing = true)
	public SecurityFilterChain openApiSecurityFilterChain(HttpSecurity http) {
		return http.securityMatcher(
						"/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**")
				.csrf(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.cors(cors -> cors.configurationSource(corsConfigurationSource()))
				.sessionManagement(
						session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.headers(
						headers ->
								headers
										.contentTypeOptions(options -> {})
										.frameOptions(FrameOptionsConfig::deny)
										.referrerPolicy(ref -> ref.policy(ReferrerPolicy.NO_REFERRER))
										.contentSecurityPolicy(
												csp ->
														csp.policyDirectives(
																"default-src 'self'; script-src 'self' 'unsafe-inline'; "
																		+ "style-src 'self' 'unsafe-inline'; img-src 'self' data:; "
																		+ "frame-ancestors 'none'")))
				.authorizeHttpRequests(
						auth ->
								auth.requestMatchers(
												HttpMethod.GET,
												"/v3/api-docs",
												"/v3/api-docs/**",
												"/swagger-ui.html",
												"/swagger-ui/**")
										.permitAll()
										.requestMatchers(
												HttpMethod.HEAD,
												"/v3/api-docs",
												"/v3/api-docs/**",
												"/swagger-ui.html",
												"/swagger-ui/**")
										.permitAll()
										.anyRequest()
										.denyAll())
				.build();
	}

	/** Cadeia principal de filtros HTTP stateless, CORS, headers OWASP e regras de autorização. */
	@Bean
	@Order(2)
	public SecurityFilterChain securityFilterChain(HttpSecurity http) {
		AuthRateLimitFilter rateLimitFilter =
				new AuthRateLimitFilter(properties.authRateLimitPerMinute(), jsonMapper);
		AuthenticationEntryPoint unauthorizedEntryPoint =
				(req, res, ex) ->
						writeSecurityError(
								res,
								HttpStatus.UNAUTHORIZED,
								"UNAUTHORIZED",
								"Autenticação ausente, inválida ou expirada.");

		return http
				.csrf(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.cors(cors -> cors.configurationSource(corsConfigurationSource()))
				.sessionManagement(
						session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.headers(
						headers ->
								headers
										.contentTypeOptions(options -> {})
										.frameOptions(FrameOptionsConfig::deny)
										.httpStrictTransportSecurity(
												hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31536000))
										.referrerPolicy(ref -> ref.policy(ReferrerPolicy.NO_REFERRER))
										.addHeaderWriter(
												new StaticHeadersWriter(
														"Permissions-Policy", "geolocation=(), microphone=(), camera=()"))
										.contentSecurityPolicy(
												csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'")))
				.authorizeHttpRequests(
						auth ->
								// ATENÇÃO: a ordem dos matchers é crítica para segurança.
								// Rotas POST públicas protegidas por rate limit (POST /api/v1/users exige ADMIN).
								auth.requestMatchers(
												HttpMethod.POST,
												"/api/v1/auth/register",
												"/api/v1/auth/login",
												"/api/v1/auth/refresh",
												"/api/v1/auth/logout",
												"/api/v1/contact-messages",
												"/api/v1/quizzes/*/attempts",
												"/api/v1/partner-companies/register",
												"/api/v1/admin/collaborators/activate")
										.permitAll()
										// Rotas GET autenticadas declaradas ANTES dos wildcards públicos "/*" correspondentes.
										.requestMatchers(
												HttpMethod.GET,
												"/api/v1/events/managed",
												"/api/v1/partner-companies/me",
												"/api/v1/partner-companies/admin",
												"/api/v1/opportunities/managed")
										.authenticated()
										.requestMatchers(
												HttpMethod.GET,
												"/health/live",
												"/health/ready",
												"/api/health",
												"/actuator/health",
												"/api/v1/events",
												"/api/v1/events/*",
												"/api/v1/quizzes",
												"/api/v1/quizzes/*",
												"/api/v1/stories",
												"/api/v1/partners",
												"/api/v1/impact-metrics",
												"/api/v1/support-resources",
												"/api/v1/faqs",
												"/api/v1/legal-documents/current",
												"/api/v1/partner-companies",
												"/api/v1/partner-companies/*",
												"/api/v1/partner-companies/*/opportunities",
												"/api/v1/opportunities",
												"/api/v1/opportunities/*")
										.permitAll()
										.anyRequest()
										.authenticated())
				.oauth2ResourceServer(
						oauth2 ->
								oauth2
										.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
										.authenticationEntryPoint(unauthorizedEntryPoint))
				.exceptionHandling(
						ex ->
								ex.authenticationEntryPoint(unauthorizedEntryPoint)
										.accessDeniedHandler(
												(req, res, deniedEx) ->
														writeSecurityError(
																res,
																HttpStatus.FORBIDDEN,
																"FORBIDDEN",
																"Você não tem permissão para acessar este recurso.")))
				.addFilterBefore(rateLimitFilter, BearerTokenAuthenticationFilter.class)
				.build();
	}

	/** Codificador de senhas BCrypt com custo configurado (>= 12 conforme Spec 04). */
	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder(properties.bcryptStrength());
	}

	/** Assina JWTs de acesso usando chave simétrica HMAC-SHA256. */
	@Bean
	public JwtEncoder jwtEncoder() {
		return new NimbusJwtEncoder(new ImmutableSecret<>(hmacSecretKey()));
	}

	/** Valida assinatura, expiração e claim 'iss' (emissor) dos JWTs recebidos no header Bearer. */
	@Bean
	public JwtDecoder jwtDecoder() {
		NimbusJwtDecoder decoder =
				NimbusJwtDecoder.withSecretKey(hmacSecretKey()).macAlgorithm(MacAlgorithm.HS256).build();
		decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.jwtIssuer()));
		return decoder;
	}

	/**
	 * Converte as claims 'role' e 'is_repo_collaborator' do JWT para autoridades Spring Security
	 * (ROLE_* e ROLE_REPO_COLLABORATOR quando aplicável).
	 */
	@Bean
	public JwtAuthenticationConverter jwtAuthenticationConverter() {
		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(
				jwt -> {
					String role = jwt.getClaimAsString("role");
					if (role == null || role.isBlank()) {
						return List.of();
					}
					String normalizedRole = role.toUpperCase(Locale.ROOT);
					boolean isRepoCollaborator = Boolean.TRUE.equals(jwt.getClaim("is_repo_collaborator"));
					if ("ADMIN".equals(normalizedRole) && isRepoCollaborator) {
						return List.of(
								new SimpleGrantedAuthority("ROLE_ADMIN"),
								new SimpleGrantedAuthority("ROLE_REPO_COLLABORATOR"));
					}
					return List.of(new SimpleGrantedAuthority("ROLE_" + normalizedRole));
				});
		return converter;
	}

	/**
	 * Restringe CORS apenas às origens explícitas resultantes da união entre FRONTEND_URL e
	 * CORS_ALLOWED_ORIGINS (ambas aceitam múltiplas origens separadas por vírgula).
	 */
	@Bean
	public CorsConfigurationSource corsConfigurationSource() {
		CorsConfiguration config = new CorsConfiguration();
		config.setAllowedOrigins(properties.normalizedCorsAllowedOrigins());
		config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Request-Id"));
		config.setExposedHeaders(List.of("X-Request-Id"));
		config.setAllowCredentials(false);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", config);
		return source;
	}

	/** Constrói a chave simétrica HMAC-SHA256 aplicando trim consistente com AppSecurityProperties. */
	private SecretKey hmacSecretKey() {
		byte[] secretBytes = properties.jwtSecret().trim().getBytes(StandardCharsets.UTF_8);
		return new SecretKeySpec(secretBytes, "HmacSHA256");
	}

	private void writeSecurityError(
			HttpServletResponse response, HttpStatus status, String code, String message)
			throws IOException {
		String requestId = MDC.get(RequestIdFilter.MDC_KEY);
		ApiErrorResponse payload =
				ApiErrorResponse.of(code, message, null, requestId != null ? requestId : "req_unknown");
		response.setStatus(status.value());
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.getWriter().write(jsonMapper.writeValueAsString(payload));
	}
}
