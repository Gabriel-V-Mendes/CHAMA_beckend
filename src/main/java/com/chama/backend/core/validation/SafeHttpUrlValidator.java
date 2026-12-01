package com.chama.backend.core.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * Valida URLs HTTP(S) sem credenciais embutidas e bloqueia endereços de loopback, link-local e
 * redes privadas (proteção contra Stored XSS e SSRF).
 */
public class SafeHttpUrlValidator implements ConstraintValidator<SafeHttpUrl, String> {

	@Override
	public boolean isValid(String value, ConstraintValidatorContext context) {
		if (value == null || value.isBlank()) {
			return true;
		}

		URI uri;
		try {
			uri = new URI(value.trim());
		} catch (URISyntaxException ex) {
			return false;
		}

		String scheme = uri.getScheme();
		if (scheme == null) {
			return false;
		}
		String normalizedScheme = scheme.toLowerCase(Locale.ROOT);
		if (!"https".equals(normalizedScheme) && !"http".equals(normalizedScheme)) {
			return false;
		}

		if (uri.getRawUserInfo() != null) {
			return false;
		}

		String host = uri.getHost();
		if (host == null || host.isBlank()) {
			return false;
		}

		String lowerHost = host.toLowerCase(Locale.ROOT);
		if (lowerHost.startsWith("[") && lowerHost.endsWith("]")) {
			lowerHost = lowerHost.substring(1, lowerHost.length() - 1);
		}

		if (isBlockedHost(lowerHost)) {
			return false;
		}

		return lowerHost.contains(".");
	}

	private boolean isBlockedHost(String host) {
		if ("localhost".equals(host)
				|| host.endsWith(".localhost")
				|| host.endsWith(".local")
				|| host.endsWith(".internal")
				|| "::1".equals(host)
				|| "0:0:0:0:0:0:0:1".equals(host)
				|| "0.0.0.0".equals(host)
				|| host.startsWith("fe80:")
				|| host.startsWith("fc")
				|| host.startsWith("fd")) {
			return true;
		}

		if (host.startsWith("127.")
				|| host.startsWith("10.")
				|| host.startsWith("169.254.")
				|| host.startsWith("192.168.")) {
			return true;
		}

		// Bloqueia faixa privada 172.16.0.0/12 (172.16.x.x .. 172.31.x.x).
		if (host.startsWith("172.")) {
			String[] parts = host.split("\\.");
			if (parts.length == 4) {
				try {
					int secondOctet = Integer.parseInt(parts[1]);
					return secondOctet >= 16 && secondOctet <= 31;
				} catch (NumberFormatException ignored) {
					return false;
				}
			}
		}

		return false;
	}
}
