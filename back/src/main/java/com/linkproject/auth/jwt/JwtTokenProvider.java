package com.linkproject.auth.jwt;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;

import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.CommonErrorCode;
import com.linkproject.member.entity.Role;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;

/**
 * Access Token(JWT)을 발급하고 검증한다. subject는 회원 ID, claim은 role, 유효 기간은 30분이다 (기능 명세 P0-3 토큰 정책).
 *
 * <p>서명 키는 {@link JwtConfig}가 정한다.
 */
public class JwtTokenProvider {

	static final Duration ACCESS_TOKEN_VALIDITY = Duration.ofMinutes(30);
	private static final String ROLE_CLAIM = "role";

	private final SecretKey key;
	private final Clock clock;

	JwtTokenProvider(SecretKey key, Clock clock) {
		this.key = key;
		this.clock = clock;
	}

	public String createAccessToken(Long memberId, Role role) {
		Instant now = clock.instant();
		return Jwts.builder()
			.subject(String.valueOf(memberId))
			.claim(ROLE_CLAIM, role.name())
			.issuedAt(Date.from(now))
			.expiration(Date.from(now.plus(ACCESS_TOKEN_VALIDITY)))
			.signWith(key, Jwts.SIG.HS256)
			.compact();
	}

	/**
	 * 토큰을 검증하고 회원 ID를 꺼낸다. 권한은 토큰이 아니라 DB의 회원 정보로 판단한다.
	 *
	 * @throws BusinessException 만료됐으면 TOKEN_EXPIRED, 위조됐거나 형식이 틀리면 INVALID_TOKEN
	 */
	public Long getMemberId(String token) {
		try {
			String subject = Jwts.parser()
				.verifyWith(key)
				.clock(() -> Date.from(clock.instant()))
				.build()
				.parseSignedClaims(token)
				.getPayload()
				.getSubject();
			return Long.valueOf(subject);
		} catch (ExpiredJwtException exception) {
			throw new BusinessException(CommonErrorCode.TOKEN_EXPIRED);
		} catch (JwtException | IllegalArgumentException exception) {
			throw new BusinessException(CommonErrorCode.INVALID_TOKEN);
		}
	}
}
