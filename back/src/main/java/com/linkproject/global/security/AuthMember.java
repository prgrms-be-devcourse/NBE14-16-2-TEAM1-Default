package com.linkproject.global.security;

import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import com.linkproject.member.entity.Role;

/**
 * 로그인한 회원. JWT 인증 필터(#12)가 토큰을 검증한 뒤 SecurityContext에 넣는 principal이다.
 *
 * <p>요청마다 DB를 조회하지 않도록 ID와 역할만 담는다. Controller에서는 {@link LoginMember}로 받는다.
 */
public record AuthMember(Long memberId, Role role) {

	/** Spring Security 권한 목록 (예: ROLE_USER). 관리자 API 제한에 쓴다. */
	public List<GrantedAuthority> authorities() {
		return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
	}
}
