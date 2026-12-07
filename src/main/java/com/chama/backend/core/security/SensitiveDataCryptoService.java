package com.chama.backend.core.security;

import com.chama.backend.core.config.AppSecurityProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

/**
 * Criptografia autenticada em repouso (AES-256-GCM) e índice cego (HMAC-SHA256) para dados
 * sensíveis/documentos (ex.: CNPJ), mitigando exposição em caso de vazamento do banco ou backups.
 */
@Service
public class SensitiveDataCryptoService {

	/** Prefixo de versão do payload cifrado para permitir futura rotação de chaves. */
	private static final String FORMAT_PREFIX = "v1:";
	/** Algoritmo de cifra autenticada AEAD (AES-256 no modo GCM). */
	private static final String AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding";
	/** Algoritmo MAC usado na geração de índices cegos determinísticos com pepper. */
	private static final String HMAC_SHA256_ALGORITHM = "HmacSHA256";
	/** Tamanho recomendado de IV (nonce) para GCM: 96 bits (12 bytes). */
	private static final int GCM_IV_LENGTH_BYTES = 12;
	/** Tamanho da tag de autenticação GCM: 128 bits (16 bytes). */
	private static final int GCM_TAG_LENGTH_BITS = 128;
	/** Tamanho mínimo válido de payload binário decodificado: IV (12) + tag GCM (16) = 28 bytes. */
	private static final int MIN_ENCRYPTED_PAYLOAD_BYTES =
			GCM_IV_LENGTH_BYTES + (GCM_TAG_LENGTH_BITS / 8);

	private final SecretKey aesKey;
	private final SecretKey hmacKey;
	private final SecureRandom secureRandom = new SecureRandom();

	/** Inicializa chaves derivadas para AES-256-GCM e HMAC-SHA256 com normalização consistente de espaços. */
	public SensitiveDataCryptoService(AppSecurityProperties properties) {
		this.aesKey = deriveAes256Key(properties.dataEncryptionKey().trim());
		this.hmacKey =
				new SecretKeySpec(
						properties.dataHashPepper().trim().getBytes(StandardCharsets.UTF_8),
						HMAC_SHA256_ALGORITHM);
	}

	/** Cifra valor sensível com AES-256-GCM e IV aleatório único de 96 bits. */
	public String encrypt(String plaintext) {
		if (plaintext == null) {
			return null;
		}
		try {
			byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
			secureRandom.nextBytes(iv);

			Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
			cipher.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
			byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

			byte[] combined = new byte[iv.length + ciphertext.length];
			System.arraycopy(iv, 0, combined, 0, iv.length);
			System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);
			return FORMAT_PREFIX + Base64.getEncoder().encodeToString(combined);
		} catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Falha ao cifrar dado sensível", ex);
		}
	}

	/** Decifra valor previamente cifrado por {@link #encrypt(String)} verificando integridade GCM. */
	public String decrypt(String encryptedValue) {
		if (encryptedValue == null) {
			return null;
		}
		if (!encryptedValue.startsWith(FORMAT_PREFIX)) {
			throw new IllegalStateException("Formato de dado cifrado não suportado");
		}
		try {
			byte[] combined = Base64.getDecoder().decode(encryptedValue.substring(FORMAT_PREFIX.length()));
			if (combined.length < MIN_ENCRYPTED_PAYLOAD_BYTES) {
				throw new IllegalStateException("Payload cifrado corrompido");
			}
			byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
			byte[] ciphertext = new byte[combined.length - GCM_IV_LENGTH_BYTES];
			System.arraycopy(combined, 0, iv, 0, iv.length);
			System.arraycopy(combined, iv.length, ciphertext, 0, ciphertext.length);

			Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
			cipher.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
			byte[] plaintext = cipher.doFinal(ciphertext);
			return new String(plaintext, StandardCharsets.UTF_8);
		} catch (GeneralSecurityException | IllegalArgumentException ex) {
			throw new IllegalStateException("Falha ao decifrar dado sensível", ex);
		}
	}

	/**
	 * Gera índice cego determinístico HMAC-SHA256 (64 chars hex) para buscas/unicidade no banco sem
	 * expor o valor original e resistente a rainbow tables sobre espaços reduzidos (ex.: CNPJ).
	 */
	public String blindIndex(String normalizedValue) {
		if (normalizedValue == null) {
			return null;
		}
		try {
			Mac mac = Mac.getInstance(HMAC_SHA256_ALGORITHM);
			mac.init(hmacKey);
			byte[] digest = mac.doFinal(normalizedValue.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Falha ao calcular índice cego HMAC-SHA256", ex);
		}
	}

	/**
	 * Retorna representação mascarada segura de CNPJ (numérico ou alfanumérico) a partir dos últimos 4
	 * caracteres ({@code [0-9A-Z]{2}[0-9]{2}}) para minimização LGPD.
	 */
	public String maskCnpjFromLast4(String last4) {
		if (last4 == null || !last4.matches("[0-9A-Z]{2}\\d{2}")) {
			return "**.***.***/****-**";
		}
		return "**.***.***/**" + last4.substring(0, 2) + "-" + last4.substring(2);
	}

	/** Deriva chave binária fixa de 256 bits via SHA-256 sobre o segredo configurado em variável de ambiente. */
	private SecretKey deriveAes256Key(String rawKey) {
		try {
			MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
			byte[] keyBytes = sha256.digest(rawKey.getBytes(StandardCharsets.UTF_8));
			return new SecretKeySpec(keyBytes, "AES");
		} catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Falha ao derivar chave AES-256", ex);
		}
	}
}
