package com.chama.backend.core.security;

import com.chama.backend.core.exception.ApiErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Rate limiter em memória por IP para proteger endpoints públicos sensíveis contra força bruta e
 * abuso, com lista explícita de rotas e limite máximo de chaves para evitar DoS de memória/CPU.
 */
public class AuthRateLimitFilter extends OncePerRequestFilter {

	private static final Logger log = LoggerFactory.getLogger(AuthRateLimitFilter.class);
	private static final long WINDOW_SECONDS = 60L;
	private static final long CLEANUP_INTERVAL_SECONDS = 30L;
	private static final int CLEANUP_THRESHOLD = 1_000;
	private static final int MAX_TRACKED_KEYS = 10_000;

	/** Lista explícita de rotas protegidas para evitar alocação ilimitada via paths aleatórios. */
	private static final Set<String> PROTECTED_POST_PATHS =
			Set.of(
					"/api/v1/users",
					"/api/v1/auth/register",
					"/api/v1/auth/login",
					"/api/v1/auth/refresh",
					"/api/v1/auth/logout",
					"/api/v1/contact-messages",
					"/api/v1/partner-companies/register");

	private static final String QUIZ_ATTEMPTS_BUCKET = "/api/v1/quizzes/*/attempts";
	private static final String QUIZ_PATH_PREFIX = "/api/v1/quizzes/";
	private static final String QUIZ_ATTEMPTS_SUFFIX = "/attempts";

	/*
	 * Sugestão de revisão (@akaMaverick, PR #3):
	 * "Que tu achas de proteger a de eventos também? Tava pensando aqui na possibilidade de
	 *  cadastros repetidos em um mesmo evento kk talvez seja bem dificil acontecer, mas por via das dúvidas"
	 * Além da constraint UNIQUE (event_id, user_id) e do lock FOR UPDATE no banco, este bucket
	 * aplica rate limit por IP em POST /api/v1/events/{id}/registrations contra abuso/flood.
	 */
	private static final String EVENT_REGISTRATIONS_BUCKET = "/api/v1/events/*/registrations";
	private static final String EVENT_PATH_PREFIX = "/api/v1/events/";
	private static final String EVENT_REGISTRATIONS_SUFFIX = "/registrations";

	private final int maxRequestsPerMinute;
	private final JsonMapper jsonMapper;
	private final ConcurrentHashMap<String, WindowCounter> counters = new ConcurrentHashMap<>();
	private final AtomicLong lastCleanupEpoch = new AtomicLong(0L);

	public AuthRateLimitFilter(int maxRequestsPerMinute, JsonMapper jsonMapper) {
		this.maxRequestsPerMinute = maxRequestsPerMinute;
		this.jsonMapper = jsonMapper;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		if (!HttpMethod.POST.matches(request.getMethod())) {
			return true;
		}
		return resolveRateLimitBucket(request.getRequestURI()) == null;
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {
		long nowEpochSecond = Instant.now().getEpochSecond();
		cleanupExpiredEntriesIfNeeded(nowEpochSecond);

		String bucket = resolveRateLimitBucket(request.getRequestURI());
		if (bucket == null) {
			filterChain.doFilter(request, response);
			return;
		}
		String key = resolveClientIp(request) + ":" + bucket;

		// Proteção fail-closed contra exaustão de heap sob DDoS distribuído por milhares de IPs.
		if (!counters.containsKey(key) && counters.size() >= MAX_TRACKED_KEYS) {
			evictExpiredEntries(nowEpochSecond);
			if (counters.size() >= MAX_TRACKED_KEYS) {
				log.warn("Rate limit saturado por volume extremo de IPs [path={}]", bucket);
				writeTooManyRequests(response, WINDOW_SECONDS);
				return;
			}
		}

		// Captura contagem e início da janela atomicamente dentro do compute() para evitar race condition.
		int[] observedCount = new int[1];
		long[] windowStart = new long[1];
		counters.compute(
				key,
				(k, current) -> {
					if (current == null || nowEpochSecond - current.windowStartEpoch >= WINDOW_SECONDS) {
						WindowCounter fresh = new WindowCounter(nowEpochSecond);
						observedCount[0] = 1;
						windowStart[0] = nowEpochSecond;
						return fresh;
					}
					observedCount[0] = current.count.incrementAndGet();
					windowStart[0] = current.windowStartEpoch;
					return current;
				});

		if (observedCount[0] > maxRequestsPerMinute) {
			long retryAfterSeconds = Math.max(1L, WINDOW_SECONDS - (nowEpochSecond - windowStart[0]));
			log.warn("Rate limit excedido [path={}, retry_after_s={}]", bucket, retryAfterSeconds);
			writeTooManyRequests(response, retryAfterSeconds);
			return;
		}

		filterChain.doFilter(request, response);
	}

	/** Normaliza a rota para um bucket fixo, evitando explosão de cardinalidade com slugs/UUIDs aleatórios. */
	private String resolveRateLimitBucket(String path) {
		if (path == null) {
			return null;
		}
		if (PROTECTED_POST_PATHS.contains(path)) {
			return path;
		}
		if (path.startsWith(QUIZ_PATH_PREFIX)
				&& path.endsWith(QUIZ_ATTEMPTS_SUFFIX)
				&& path.length() > QUIZ_PATH_PREFIX.length() + QUIZ_ATTEMPTS_SUFFIX.length()) {
			String slug =
					path.substring(QUIZ_PATH_PREFIX.length(), path.length() - QUIZ_ATTEMPTS_SUFFIX.length());
			if (!slug.contains("/")) {
				return QUIZ_ATTEMPTS_BUCKET;
			}
		}
		if (path.startsWith(EVENT_PATH_PREFIX)
				&& path.endsWith(EVENT_REGISTRATIONS_SUFFIX)
				&& path.length() > EVENT_PATH_PREFIX.length() + EVENT_REGISTRATIONS_SUFFIX.length()) {
			String eventSegment =
					path.substring(
							EVENT_PATH_PREFIX.length(), path.length() - EVENT_REGISTRATIONS_SUFFIX.length());
			if (!eventSegment.contains("/")) {
				return EVENT_REGISTRATIONS_BUCKET;
			}
		}
		return null;
	}

	private void writeTooManyRequests(HttpServletResponse response, long retryAfterSeconds)
			throws IOException {
		String requestId = MDC.get(RequestIdFilter.MDC_KEY);
		ApiErrorResponse payload =
				ApiErrorResponse.of(
						"RATE_LIMIT_EXCEEDED",
						"Muitas tentativas em sequência. Aguarde alguns instantes e tente novamente.",
						null,
						requestId != null ? requestId : "req_unknown");

		response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
		response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.getWriter().write(jsonMapper.writeValueAsString(payload));
	}

	private String resolveClientIp(HttpServletRequest request) {
		// Usa remoteAddr (que respeita server.forward-headers-strategy=native apenas para proxies confiáveis).
		String remoteAddr = request.getRemoteAddr();
		return remoteAddr != null ? remoteAddr : "unknown";
	}

	private void cleanupExpiredEntriesIfNeeded(long nowEpochSecond) {
		if (counters.size() <= CLEANUP_THRESHOLD) {
			return;
		}
		long previousCleanup = lastCleanupEpoch.get();
		if (nowEpochSecond - previousCleanup >= CLEANUP_INTERVAL_SECONDS
				&& lastCleanupEpoch.compareAndSet(previousCleanup, nowEpochSecond)) {
			evictExpiredEntries(nowEpochSecond);
		}
	}

	private void evictExpiredEntries(long nowEpochSecond) {
		counters.entrySet()
				.removeIf(entry -> nowEpochSecond - entry.getValue().windowStartEpoch >= WINDOW_SECONDS);
	}

	private static final class WindowCounter {
		private final long windowStartEpoch;
		private final AtomicInteger count = new AtomicInteger(1);

		private WindowCounter(long windowStartEpoch) {
			this.windowStartEpoch = windowStartEpoch;
		}
	}
}
