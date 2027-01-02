package com.linkproject.auth.social;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Locale;

import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import com.linkproject.auth.exception.AuthErrorCode;
import com.linkproject.global.error.BusinessException;
import com.linkproject.member.entity.SocialProvider;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;

/**
 * 카카오·구글 서버와 통신한다 (OAuth 2.0 인가 코드 방식). 실패하면 모두 SOCIAL_AUTH_FAILED이고, 원인은 로그에 남긴다.
 *
 * <p>인가 코드와 소셜 서비스의 토큰은 로그에 남기지 않고 저장하지도 않는다.
 */
@Slf4j
@Component
public class SocialLoginClient {

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

	private final SocialLoginProperties properties;
	private final RestClient restClient;

	public SocialLoginClient(SocialLoginProperties properties) {
		this.properties = properties;
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
			HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
		requestFactory.setReadTimeout(READ_TIMEOUT);
		this.restClient = RestClient.builder().requestFactory(requestFactory).build();
	}

	/** 사용자를 보낼 소셜 로그인 페이지 주소. */
	public URI getAuthorizeUri(SocialProvider provider, String state) {
		SocialLoginProperties.Provider settings = getSettings(provider);
		UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(settings.authorizeUri())
			.queryParam("response_type", "code")
			.queryParam("client_id", "{clientId}")
			.queryParam("redirect_uri", "{redirectUri}")
			.queryParam("state", "{state}");
		if (settings.scope() != null && !settings.scope().isBlank()) {
			builder.queryParam("scope", settings.scope());
		}
		return builder.encode().buildAndExpand(settings.clientId(), getRedirectUri(provider), state).toUri();
	}

	/** 콜백으로 받은 인가 코드로 사용자 정보를 가져온다. */
	public SocialUser getUser(SocialProvider provider, String code) {
		SocialLoginProperties.Provider settings = getSettings(provider);
		try {
			JsonNode user = restClient.get()
				.uri(settings.userInfoUri())
				.headers(headers -> headers.setBearerAuth(getAccessToken(provider, settings, code)))
				.accept(MediaType.APPLICATION_JSON)
				.retrieve()
				.body(JsonNode.class);
			SocialUser socialUser = user == null ? null : parse(provider, user);
			if (socialUser == null || socialUser.id() == null) {
				throw failed(provider, "사용자 정보에 회원 번호가 없음");
			}
			return socialUser;
		} catch (RestClientResponseException exception) {
			throw failed(provider, "HTTP " + exception.getStatusCode().value() + ", error="
				+ getError(exception));
		} catch (RestClientException exception) {
			// 메시지에는 받은 응답의 일부가 들어갈 수 있어 예외 종류만 남긴다
			throw failed(provider, exception.getClass().getSimpleName());
		}
	}

	private String getAccessToken(SocialProvider provider, SocialLoginProperties.Provider settings, String code) {
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("grant_type", "authorization_code");
		form.add("client_id", settings.clientId());
		form.add("client_secret", settings.clientSecret());
		form.add("redirect_uri", getRedirectUri(provider));
		form.add("code", code);
		JsonNode token = restClient.post()
			.uri(settings.tokenUri())
			.contentType(MediaType.APPLICATION_FORM_URLENCODED)
			.accept(MediaType.APPLICATION_JSON)
			.body(form)
			.retrieve()
			.body(JsonNode.class);
		String accessToken = token == null ? null : text(token.path("access_token"));
		if (accessToken == null) {
			throw failed(provider, "토큰 응답에 access_token이 없음");
		}
		return accessToken;
	}

	/** 응답에는 인가 코드가 들어 있을 수 있으므로 error 값만 꺼낸다. */
	private static String getError(RestClientResponseException exception) {
		try {
			JsonNode body = exception.getResponseBodyAs(JsonNode.class);
			return body == null ? null : text(body.path("error"));
		} catch (RuntimeException ignored) {
			return null; // JSON이 아닌 응답
		}
	}

	private static SocialUser parse(SocialProvider provider, JsonNode user) {
		return switch (provider) {
			case KAKAO -> {
				JsonNode account = user.path("kakao_account");
				boolean verified = isTrue(account.path("is_email_valid")) && isTrue(account.path("is_email_verified"));
				yield new SocialUser(provider, text(user.path("id")), verified ? text(account.path("email")) : null,
					text(account.path("profile").path("nickname")));
			}
			case GOOGLE -> new SocialUser(provider, text(user.path("sub")),
				isTrue(user.path("email_verified")) ? text(user.path("email")) : null, text(user.path("name")));
		};
	}

	/** 구글은 true를 문자열로 줄 수도 있다. */
	private static boolean isTrue(JsonNode node) {
		return "true".equals(text(node));
	}

	private static String text(JsonNode node) {
		String value = node.isValueNode() && !node.isNull() ? node.asString() : "";
		return value.isBlank() ? null : value;
	}

	private SocialLoginProperties.Provider getSettings(SocialProvider provider) {
		SocialLoginProperties.Provider settings = properties.providers().get(provider);
		if (settings == null || !settings.isConfigured()) {
			throw failed(provider, "환경변수에 클라이언트 키가 없음");
		}
		return settings;
	}

	private String getRedirectUri(SocialProvider provider) {
		return properties.apiOrigin() + "/api/auth/oauth2/" + provider.name().toLowerCase(Locale.ROOT) + "/callback";
	}

	private static BusinessException failed(SocialProvider provider, String reason) {
		log.warn("소셜 로그인 실패 ({}): {}", provider, reason);
		return new BusinessException(AuthErrorCode.SOCIAL_AUTH_FAILED);
	}
}
