package com.linkproject.auth.social;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.linkproject.global.config.CorsConfig;
import com.linkproject.member.entity.SocialProvider;

/**
 * 소셜 로그인 설정 ({@code social-login.*}). 키를 넣지 않은 서비스는 쓸 수 없지만 서버는 켜진다.
 *
 * @param apiOrigin 이 서버의 주소. 소셜 서비스에 등록한 콜백 주소를 만들 때 쓴다
 */
@ConfigurationProperties("social-login")
public record SocialLoginProperties(String apiOrigin, Map<SocialProvider, Provider> providers) {

	public SocialLoginProperties {
		if (providers.values().stream().anyMatch(Provider::isConfigured) && !CorsConfig.isOrigin(apiOrigin)) {
			throw new IllegalStateException("소셜 로그인 키를 넣었으면 API_ORIGIN에 이 서버의 주소를 "
				+ "https://api.example.com처럼 경로와 끝의 / 없이 넣어 주세요. (받은 값: " + apiOrigin + ")");
		}
	}

	/** 소셜 로그인 서비스 하나의 설정. 주소는 바뀌지 않지만 테스트에서 가짜 서버로 바꾸려고 설정으로 둔다. */
	public record Provider(String clientId, String clientSecret, String scope, String authorizeUri, String tokenUri,
		String userInfoUri) {

		boolean isConfigured() {
			return !clientId.isBlank() && !clientSecret.isBlank();
		}

		/** 로그에 비밀키가 남지 않게 한다. */
		@Override
		public String toString() {
			return "Provider[configured=" + isConfigured() + "]";
		}
	}
}
