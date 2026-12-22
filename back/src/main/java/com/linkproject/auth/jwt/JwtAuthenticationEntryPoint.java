package com.linkproject.auth.jwt;

import java.io.IOException;

import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import com.linkproject.global.error.CommonErrorCode;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.global.error.ErrorResponseWriter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * 로그인이 필요한 API를 인증 없이 불렀을 때 공통 응답 형식으로 응답한다.
 * {@link JwtAuthenticationFilter}가 적어 둔 이유(만료·위조·정지)가 있으면 그 코드로, 없으면 UNAUTHORIZED로 응답한다.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

	private final ErrorResponseWriter errorResponseWriter;

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response,
		AuthenticationException authException) throws IOException {
		Object reason = request.getAttribute(JwtAuthenticationFilter.ERROR_CODE_ATTRIBUTE);
		errorResponseWriter.write(response, reason instanceof ErrorCode code ? code : CommonErrorCode.UNAUTHORIZED);
	}
}
