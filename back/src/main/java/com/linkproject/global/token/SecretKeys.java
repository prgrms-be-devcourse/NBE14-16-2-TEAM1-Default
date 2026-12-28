package com.linkproject.global.token;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;

/**
 * 환경변수로 받은 비밀 값을 HMAC 키로 바꾼다. 비밀 값은 로그와 예외 메시지에 남기지 않는다.
 */
@Slf4j
public final class SecretKeys {

	private static final int MIN_SECRET_BYTES = 32;

	private SecretKeys() {
	}

	/**
	 * local에서 값이 없으면 서버를 켤 때마다 임의의 키를 만든다. 다른 환경에서 값이 없으면 서버를 띄우지 않는다.
	 *
	 * @param name 환경변수 이름. 안내 문구에 쓴다
	 */
	public static SecretKey resolve(String name, String secret, boolean local) {
		if (secret.isBlank()) {
			if (!local) {
				throw new IllegalStateException("환경변수 " + name + "이 없습니다. 32바이트 이상의 키를 넣어 주세요.");
			}
			log.info("{}이 없어 임의의 키를 씁니다. 서버를 다시 켜면 이전 토큰은 쓸 수 없습니다.", name);
			return Jwts.SIG.HS256.key().build();
		}

		byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
		if (secretBytes.length < MIN_SECRET_BYTES) {
			throw new IllegalStateException(
				name + "은 32바이트 이상이어야 합니다. 현재 " + secretBytes.length + "바이트입니다.");
		}
		return Keys.hmacShaKeyFor(secretBytes);
	}
}
