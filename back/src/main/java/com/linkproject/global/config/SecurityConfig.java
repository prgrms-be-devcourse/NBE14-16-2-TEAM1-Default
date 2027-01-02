package com.linkproject.global.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import com.linkproject.auth.jwt.JwtAuthenticationEntryPoint;
import com.linkproject.auth.jwt.JwtAuthenticationFilter;
import com.linkproject.auth.jwt.JwtTokenProvider;
import com.linkproject.global.error.CommonErrorCode;
import com.linkproject.global.error.ErrorResponseWriter;
import com.linkproject.member.entity.Role;
import com.linkproject.member.service.MemberService;

import jakarta.servlet.DispatcherType;

/**
 * Spring Security 기본 설정.
 *
 * <ul>
 *   <li>토큰(JWT)으로 인증하는 API 서버라서 세션·CSRF·폼 로그인·HTTP Basic을 쓰지 않는다.</li>
 *   <li>공개 경로 외에는 모두 Access Token이 필요하다. 토큰은 {@link JwtAuthenticationFilter}가 검증한다.</li>
 *   <li>관리자 경로는 ADMIN만 쓸 수 있다. 역할은 토큰이 아니라 DB의 값으로 확인한다.</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

	/**
	 * 인증 없이 열어 두는 경로: 회원가입, 로그인, 탈퇴 복구, 토큰 재발급·로그아웃(쿠키로 확인), Swagger UI, API 문서, H2 콘솔(local).
	 * Swagger의 자물쇠 표시도 이 값을 따른다.
	 */
	static final List<String> PUBLIC_PATHS = List.of(
		"/api/auth/signup",
		"/api/auth/login",
		"/api/auth/restore",
		"/api/auth/refresh",
		"/api/auth/logout",
		"/api/auth/oauth2/**", // 소셜 로그인. state 쿠키로 확인한다
		"/swagger-ui.html",
		"/swagger-ui/**",
		"/v3/api-docs/**",
		"/h2-console/**");

	/** 관리자(ADMIN)만 쓰는 경로. Swagger의 40300 예시도 이 값을 따른다. */
	static final String ADMIN_PATH = "/api/admin/**";

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtTokenProvider jwtTokenProvider,
		MemberService memberService, JwtAuthenticationEntryPoint authenticationEntryPoint,
		ErrorResponseWriter errorResponseWriter) throws Exception {
		http
				// 허용할 주소는 CorsConfig에서 정한다. 사전 요청에는 토큰이 없으므로 인증보다 먼저 처리한다
				.cors(Customizer.withDefaults())
				.csrf(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.logout(AbstractHttpConfigurer::disable)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				// H2 콘솔은 화면을 iframe으로 그리므로 같은 출처의 frame을 허용한다
				.headers(headers -> headers.frameOptions(frameOptions -> frameOptions.sameOrigin()))
				.authorizeHttpRequests(auth -> auth
						.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
						.requestMatchers(PUBLIC_PATHS.toArray(String[]::new)).permitAll()
						.requestMatchers(ADMIN_PATH).hasRole(Role.ADMIN.name())
						.anyRequest().authenticated())
				.exceptionHandling(exceptions -> exceptions
						.authenticationEntryPoint(authenticationEntryPoint)
						.accessDeniedHandler((request, response, exception) ->
								errorResponseWriter.write(response, CommonErrorCode.FORBIDDEN)))
				.addFilterBefore(new JwtAuthenticationFilter(jwtTokenProvider, memberService),
						UsernamePasswordAuthenticationFilter.class);
		return http.build();
	}

	/** 비밀번호 해시 (BCrypt). 회원가입·로그인·비밀번호 변경에서 사용한다. */
	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}
}
