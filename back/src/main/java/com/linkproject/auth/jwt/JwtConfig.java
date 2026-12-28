package com.linkproject.auth.jwt;

import java.time.Clock;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import com.linkproject.global.token.SecretKeys;

/**
 * JWT 서명 키 설정. 키는 환경변수 {@code JWT_SECRET}으로 주입하고 저장소에 올리지 않는다 (기능 명세 8장).
 *
 * <p>local에서 키가 없으면 서버를 켤 때마다 임의의 키를 만든다. 서버를 다시 켜면 이전 토큰은 쓸 수 없다.
 * 다른 환경에서 키가 없으면 서버를 띄우지 않는다.
 */
@Configuration
public class JwtConfig {

	@Bean
	public JwtTokenProvider jwtTokenProvider(@Value("${jwt.secret:}") String secret, Environment environment) {
		boolean local = environment.acceptsProfiles(Profiles.of("local"));
		return new JwtTokenProvider(resolveKey(secret, local), Clock.systemUTC());
	}

	static SecretKey resolveKey(String secret, boolean local) {
		return SecretKeys.resolve("JWT_SECRET", secret, local);
	}
}
