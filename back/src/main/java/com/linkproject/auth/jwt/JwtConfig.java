package com.linkproject.auth.jwt;

import java.nio.charset.StandardCharsets;
import java.time.Clock;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;

/**
 * JWT 서명 키 설정. 키는 환경변수 {@code JWT_SECRET}으로 주입하고 저장소에 올리지 않는다 (기능 명세 8장).
 *
 * <p>local에서 키가 없으면 서버를 켤 때마다 임의의 키를 만든다. 서버를 다시 켜면 이전 토큰은 쓸 수 없다.
 * 다른 환경에서 키가 없으면 서버를 띄우지 않는다.
 */
@Slf4j
@Configuration
public class JwtConfig {

	private static final int MIN_SECRET_BYTES = 32;

	@Bean
	public JwtTokenProvider jwtTokenProvider(@Value("${jwt.secret:}") String secret, Environment environment) {
		boolean local = environment.acceptsProfiles(Profiles.of("local"));
		return new JwtTokenProvider(resolveKey(secret, local), Clock.systemUTC());
	}

	static SecretKey resolveKey(String secret, boolean local) {
		if (secret.isBlank()) {
			if (!local) {
				throw new IllegalStateException("환경변수 JWT_SECRET이 없습니다. 32바이트 이상의 서명 키를 넣어 주세요.");
			}
			log.info("JWT_SECRET이 없어 임의의 서명 키를 씁니다. 서버를 다시 켜면 다시 로그인해야 합니다.");
			return Jwts.SIG.HS256.key().build();
		}

		byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
		if (secretBytes.length < MIN_SECRET_BYTES) {
			throw new IllegalStateException("JWT_SECRET은 32바이트 이상이어야 합니다. 현재 " + secretBytes.length + "바이트입니다.");
		}
		return Keys.hmacShaKeyFor(secretBytes);
	}
}
