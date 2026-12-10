package com.chama.backend.core.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Valida URLs HTTP(S) sem credenciais embutidas e bloqueia endereços de loopback, link-local,
 * CGNAT, IPv4-mapped IPv6 e redes privadas (proteção contra Stored XSS e SSRF sem DNS lookup).
 */
public class SafeHttpUrlValidator implements ConstraintValidator<SafeHttpUrl, String> {

	/** Identifica literais IPv4 canônicos (4 octetos decimais) ou formas numéricas/octais/hex suspeitas. */
	private static final Pattern IPV4_LITERAL_PATTERN =
			Pattern.compile("^[0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+$");

	private static final Pattern NUMERIC_OR_HEX_HOST_PATTERN =
			Pattern.compile("^(0x[0-9a-f]+|[0-9]+)(\\.(0x[0-9a-f]+|[0-9]+))*$");

	/** Valida esquema HTTP(S), ausência de credenciais e host público seguro. */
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

		// Rejeita credenciais embutidas na URL (ex.: https://user:pass@host).
		if (uri.getRawUserInfo() != null) {
			return false;
		}

		String host = uri.getHost();
		if (host == null || host.isBlank()) {
			return false;
		}

		String lowerHost = host.toLowerCase(Locale.ROOT);
		boolean isBracketedIpv6 = lowerHost.startsWith("[") && lowerHost.endsWith("]");
		if (isBracketedIpv6) {
			lowerHost = lowerHost.substring(1, lowerHost.length() - 1);
		} else {
			// Remove trailing dots de FQDNs absolutos (ex.: "localhost.", "metadata.google.internal.")
			// para impedir bypass de bloqueio de domínios internos/loopback.
			while (lowerHost.endsWith(".")) {
				lowerHost = lowerHost.substring(0, lowerHost.length() - 1);
			}
			if (lowerHost.isBlank() || lowerHost.startsWith(".") || lowerHost.contains("..")) {
				return false;
			}
		}

		if (isBlockedHost(lowerHost, isBracketedIpv6)) {
			return false;
		}

		// Literais IPv6 públicos válidos já foram validados em isBlockedHost; domínios exigem TLD/ponto.
		return isBracketedIpv6 || lowerHost.contains(".");
	}

	/** Bloqueia domínios locais/internos e qualquer literal IPv4/IPv6 não roteável publicamente. */
	private boolean isBlockedHost(String host, boolean isBracketedIpv6) {
		// Bloqueia nomes de loopback e sufixos de rede local/corporativa.
		if ("localhost".equals(host)
				|| host.endsWith(".localhost")
				|| host.endsWith(".local")
				|| host.endsWith(".internal")) {
			return true;
		}

		// Trata literais IPv6 (com colchetes ou contendo ':'), evitando falso positivo em domínios "fc*"/"fd*".
		if (isBracketedIpv6 || host.contains(":")) {
			return isBlockedIpv6Literal(host);
		}

		// Trata literais IPv4 canônicos e rejeita formas ofuscadas (decimal único, octal com zero à esquerda, hex).
		if (NUMERIC_OR_HEX_HOST_PATTERN.matcher(host).matches()) {
			return isBlockedIpv4Literal(host);
		}

		return false;
	}

	/** Verifica se um literal IPv4 é inválido, ofuscado ou pertence a faixa privada/reservada. */
	private boolean isBlockedIpv4Literal(String host) {
		if (!IPV4_LITERAL_PATTERN.matcher(host).matches()) {
			return true;
		}
		String[] parts = host.split("\\.");
		int[] octets = new int[4];
		for (int i = 0; i < 4; i++) {
			// Bloqueia notação octal (ex.: 0177.0.0.1) que alguns parsers interpretam como loopback.
			if (parts[i].length() > 1 && parts[i].startsWith("0")) {
				return true;
			}
			try {
				int octet = Integer.parseInt(parts[i]);
				if (octet < 0 || octet > 255) {
					return true;
				}
				octets[i] = octet;
			} catch (NumberFormatException ex) {
				return true;
			}
		}
		return isNonPublicIpv4(octets[0], octets[1], octets[2], octets[3]);
	}

	/** Verifica faixas IPv4 não públicas (RFC 1918, RFC 6598 CGNAT, loopback, link-local, multicast). */
	private boolean isNonPublicIpv4(int a, int b, int c, int d) {
		if (a == 0 || a == 10 || a == 127) {
			return true; // 0.0.0.0/8 ("this network"), 10.0.0.0/8 (RFC 1918), 127.0.0.0/8 (loopback)
		}
		if (a == 100 && b >= 64 && b <= 127) {
			return true; // 100.64.0.0/10 (Carrier-Grade NAT / cloud internal)
		}
		if (a == 169 && b == 254) {
			return true; // 169.254.0.0/16 (link-local / cloud metadata IMDS)
		}
		if (a == 172 && b >= 16 && b <= 31) {
			return true; // 172.16.0.0/12 (RFC 1918)
		}
		if (a == 192 && b == 168) {
			return true; // 192.168.0.0/16 (RFC 1918)
		}
		if (a == 192 && b == 0 && (c == 0 || c == 2)) {
			return true; // 192.0.0.0/24 e TEST-NET-1
		}
		if (a == 198 && (b == 18 || b == 19)) {
			return true; // 198.18.0.0/15 (RFC 2544 benchmark / redes internas)
		}
		if (a >= 224) {
			return true; // Multicast (224.0.0.0/4) e reservado/broadcast (240.0.0.0/4)
		}
		return false;
	}

	/**
	 * Analisa literais IPv6 via {@link InetAddress} sem disparar DNS (apenas literais contendo ':') e
	 * bloqueia loopback, link-local, ULA (fc00::/7), multicast e IPv4-mapped IPv6 privados.
	 */
	private boolean isBlockedIpv6Literal(String host) {
		// Rejeita escopos de interface (ex.: fe80::1%eth0) e caracteres fora de literal IPv6.
		if (host.contains("%") || !host.matches("^[0-9a-f:.]+$")) {
			return true;
		}
		try {
			InetAddress address = InetAddress.getByName("[" + host + "]");
			if (address.isAnyLocalAddress()
					|| address.isLoopbackAddress()
					|| address.isLinkLocalAddress()
					|| address.isSiteLocalAddress()
					|| address.isMulticastAddress()) {
				return true;
			}
			byte[] bytes = address.getAddress();
			// Java desempacota ::ffff:a.b.c.d para Inet4Address (4 bytes): validar faixas IPv4.
			if (bytes.length == 4) {
				return isNonPublicIpv4(bytes[0] & 0xFF, bytes[1] & 0xFF, bytes[2] & 0xFF, bytes[3] & 0xFF);
			}
			if (bytes.length == 16) {
				int firstByte = bytes[0] & 0xFF;
				int secondByte = bytes[1] & 0xFF;
				// ULA fc00::/7 (fc00..fdff) e link-local fe80::/10 (fe80..febf)
				if ((firstByte & 0xFE) == 0xFC) {
					return true;
				}
				if (firstByte == 0xFE && (secondByte & 0xC0) == 0x80) {
					return true;
				}
				// Discard-only 100::/64 (RFC 6666)
				if (firstByte == 0x01
						&& secondByte == 0x00
						&& bytes[2] == 0
						&& bytes[3] == 0
						&& bytes[4] == 0
						&& bytes[5] == 0
						&& bytes[6] == 0
						&& bytes[7] == 0) {
					return true;
				}
				// Teredo 2001:0000::/32 (RFC 4380 — encapsula IPv4 arbitrário)
				if (firstByte == 0x20 && secondByte == 0x01 && bytes[2] == 0 && bytes[3] == 0) {
					return true;
				}
				// 6to4 2002::/16 (RFC 3056): valida o IPv4 embutido nos bytes 2..5
				if (firstByte == 0x20 && secondByte == 0x02) {
					return isNonPublicIpv4(
							bytes[2] & 0xFF, bytes[3] & 0xFF, bytes[4] & 0xFF, bytes[5] & 0xFF);
				}
				// NAT64 local-use 64:ff9b:1::/48 (RFC 8215 — uso privado)
				if (firstByte == 0x00
						&& secondByte == 0x64
						&& (bytes[2] & 0xFF) == 0xFF
						&& (bytes[3] & 0xFF) == 0x9B
						&& bytes[4] == 0x00
						&& bytes[5] == 0x01) {
					return true;
				}
				// NAT64 well-known 64:ff9b::/96 (RFC 6052): valida o IPv4 embutido nos bytes 12..15
				if (firstByte == 0x00
						&& secondByte == 0x64
						&& (bytes[2] & 0xFF) == 0xFF
						&& (bytes[3] & 0xFF) == 0x9B
						&& bytes[4] == 0
						&& bytes[5] == 0
						&& bytes[6] == 0
						&& bytes[7] == 0
						&& bytes[8] == 0
						&& bytes[9] == 0
						&& bytes[10] == 0
						&& bytes[11] == 0) {
					return isNonPublicIpv4(
							bytes[12] & 0xFF, bytes[13] & 0xFF, bytes[14] & 0xFF, bytes[15] & 0xFF);
				}
				// IPv4-compatible (::a.b.c.d)
				boolean allZeroPrefix = true;
				for (int i = 0; i < 12; i++) {
					if (bytes[i] != 0) {
						allZeroPrefix = false;
						break;
					}
				}
				if (allZeroPrefix) {
					return isNonPublicIpv4(
							bytes[12] & 0xFF, bytes[13] & 0xFF, bytes[14] & 0xFF, bytes[15] & 0xFF);
				}
			}
			return false;
		} catch (UnknownHostException ex) {
			return true;
		}
	}
}
