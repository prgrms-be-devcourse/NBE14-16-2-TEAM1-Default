package com.linkproject.global.token;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/**
 * 토큰 해시에 쓰는 서버 비밀키 설정. 키는 환경변수 {@code TOKEN_SECRET}으로 주입하고 저장소에 올리지 않는다.
 */
@Configuration
public class TokenConfig {

	@Bean
	public TokenHasher tokenHasher(@Value("${token.secret:}") String secret, Environment environment) {
		boolean local = environment.acceptsProfiles(Profiles.of("local"));
		return new TokenHasher(SecretKeys.resolve("TOKEN_SECRET", secret, local));
	}
}
