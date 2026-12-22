package com.linkproject.auth.jwt;

import java.io.IOException;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.linkproject.auth.exception.AuthErrorCode;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.CommonErrorCode;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.global.security.AuthMember;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.MemberStatus;
import com.linkproject.member.service.MemberService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * Authorization 헤더의 Access Token을 검증해 {@link AuthMember}를 SecurityContext에 넣는다.
 *
 * <ul>
 *   <li>요청마다 회원 상태를 확인한다. 정지·탈퇴한 회원은 토큰이 유효해도 거부한다 (기능 명세 P0-3)</li>
 *   <li>토큰이 잘못돼도 여기서 바로 응답하지 않고 이유만 요청에 적어 둔다. 인증이 필요한 API면
 *       {@link JwtAuthenticationEntryPoint}가 그 이유로 응답하고, 공개 API(가입·로그인)는 그대로 통과한다</li>
 * </ul>
 *
 * <p>빈으로 등록하면 서블릿 필터로 한 번 더 등록되므로 SecurityConfig에서 직접 만든다.
 */
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

	static final String ERROR_CODE_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + ".ERROR_CODE";
	private static final String BEARER_PREFIX = "Bearer ";

	private final JwtTokenProvider jwtTokenProvider;
	private final MemberService memberService;

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
		throws ServletException, IOException {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header != null && header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
			try {
				authenticate(header.substring(BEARER_PREFIX.length()).strip());
			} catch (BusinessException exception) {
				request.setAttribute(ERROR_CODE_ATTRIBUTE, exception.getErrorCode());
			}
		}
		filterChain.doFilter(request, response);
	}

	private void authenticate(String token) {
		Member member = memberService.findById(jwtTokenProvider.getMemberId(token))
			.orElseThrow(() -> new BusinessException(CommonErrorCode.INVALID_TOKEN));
		if (!member.isActive()) {
			throw new BusinessException(rejectReason(member.getStatus()));
		}

		AuthMember authMember = new AuthMember(member.getId(), member.getRole());
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(
			UsernamePasswordAuthenticationToken.authenticated(authMember, null, authMember.authorities()));
		SecurityContextHolder.setContext(context);
	}

	private static ErrorCode rejectReason(MemberStatus status) {
		return status == MemberStatus.SUSPENDED ? AuthErrorCode.USER_SUSPENDED : CommonErrorCode.INVALID_TOKEN;
	}
}
