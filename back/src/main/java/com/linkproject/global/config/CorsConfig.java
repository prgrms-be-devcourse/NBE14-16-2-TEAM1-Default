package com.linkproject.global.config;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * 프론트에서 쿠키를 포함해 API를 부를 수 있게 한다 (API 명세 1-4). 허용할 주소는 환경변수 {@code FRONTEND_ORIGINS}로 받는다.
 *
 * <p>프론트와 API가 같은 사이트일 때만 로그인 쿠키(SameSite=Strict)가 전달된다. 도메인이 완전히 다르면 이 설정만으로는 안 되고
 * 쿠키 속성도 바꿔야 한다.
 */
@Configuration
public class CorsConfig {

	private static final String API_PATH = "/api/**";
	private static final List<String> METHODS = List.of("GET", "POST", "PUT", "PATCH", "DELETE");
	private static final List<String> HEADERS = List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE);
	/** 브라우저가 사전 요청(OPTIONS)의 결과를 기억하는 시간. */
	private static final Duration MAX_AGE = Duration.ofHours(1);

	/** 이름이 corsConfigurationSource여야 Spring Security가 찾아 쓴다. */
	@Bean
	public CorsConfigurationSource corsConfigurationSource(@Value("${cors.allowed-origins}") List<String> origins) {
		validate(origins);

		CorsConfiguration configuration = new CorsConfiguration();
		configuration.setAllowedOrigins(origins);
		configuration.setAllowedMethods(METHODS);
		configuration.setAllowedHeaders(HEADERS);
		configuration.setAllowCredentials(true);
		configuration.setMaxAge(MAX_AGE);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration(API_PATH, configuration);
		return source;
	}

	private static void validate(List<String> origins) {
		if (origins.isEmpty()) {
			throw new IllegalStateException("FRONTEND_ORIGINS에 프론트 주소를 넣어 주세요. 예: https://example.com");
		}
		origins.stream().filter(origin -> !isOrigin(origin)).findFirst().ifPresent(origin -> {
			throw new IllegalStateException("FRONTEND_ORIGINS는 https://example.com처럼 경로와 끝의 / 없이 넣어 주세요. "
				+ "*은 쓸 수 없습니다. (받은 값: " + origin + ")");
		});
	}

	/** 브라우저가 Origin 헤더로 보내는 형식(프로토콜, 도메인, 포트)인지. */
	private static boolean isOrigin(String value) {
		try {
			URI uri = URI.create(value);
			String port = uri.getPort() == -1 ? "" : ":" + uri.getPort();
			return ("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
				&& uri.getHost() != null
				&& value.equals(uri.getScheme() + "://" + uri.getHost() + port);
		} catch (IllegalArgumentException exception) {
			return false;
		}
	}
}
