package com.linkproject.global.token;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.SecretKey;

/**
 * 토큰과 인증번호를 HMAC-SHA256(서버 비밀키)으로 해시한다. 결과는 16진수 64자다.
 *
 * <p>같은 값은 해시도 같아서 DB에서 찾을 수 있다. 비밀키가 없으면 해시를 계산할 수 없으므로, 6자리 인증번호처럼
 * 경우의 수가 적은 값도 DB만 보고는 알아낼 수 없다. 비밀번호에는 쓰지 않는다 (BCrypt를 쓴다).
 */
public class TokenHasher {

	private static final String ALGORITHM = "HmacSHA256";

	private final SecretKey key;

	public TokenHasher(SecretKey key) {
		this.key = key;
	}

	public String hash(String value) {
		try {
			// Mac은 여러 스레드가 함께 쓸 수 없어 부를 때마다 만든다
			Mac mac = Mac.getInstance(ALGORITHM);
			mac.init(key);
			return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
		} catch (GeneralSecurityException exception) {
			throw new IllegalStateException("HMAC-SHA256 해시를 만들 수 없습니다.", exception);
		}
	}
}
