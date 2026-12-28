package com.linkproject.auth.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.CommonErrorCode;
import com.linkproject.global.error.ErrorCode;
import com.linkproject.global.token.SignedTokenProvider;
import com.linkproject.global.token.SignedTokenPurpose;
import com.linkproject.member.entity.Role;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;

class JwtTokenProviderTest {

	private static final Instant NOW = Instant.parse("2026-12-22T00:00:00Z");

	private final SecretKey key = Jwts.SIG.HS256.key().build();
	private final JwtTokenProvider provider = providerAt(NOW);

	private JwtTokenProvider providerAt(Instant instant) {
		return new JwtTokenProvider(key, Clock.fixed(instant, ZoneOffset.UTC));
	}

	@Test
	void 발급한_토큰에서_회원_ID를_꺼낸다() {
		String token = provider.createAccessToken(7L, Role.USER);

		assertThat(provider.getMemberId(token)).isEqualTo(7L);
	}

	/** 두 비밀키(JWT_SECRET, TOKEN_SECRET)를 실수로 같게 정한 경우에도 서로 바꿔 쓸 수 없어야 한다. */
	@ParameterizedTest
	@EnumSource
	void 서명_토큰과_Access_Token은_비밀키가_같아도_바꿔_쓸_수_없다(SignedTokenPurpose purpose) {
		SignedTokenProvider signedTokenProvider = new SignedTokenProvider(key, Clock.fixed(NOW, ZoneOffset.UTC));
		String signedToken = signedTokenProvider.create(purpose, 7L);
		String accessToken = provider.createAccessToken(7L, Role.USER);

		assertThatThrownBy(() -> provider.getMemberId(signedToken))
			.isInstanceOf(BusinessException.class)
			.extracting(exception -> ((BusinessException)exception).getErrorCode())
			.isEqualTo(CommonErrorCode.INVALID_TOKEN);
		assertThat(signedTokenProvider.getMemberId(purpose, accessToken)).isEmpty();
	}

	@Test
	void 토큰에는_회원_ID와_역할과_30분_뒤_만료_시각이_들어간다() {
		String token = provider.createAccessToken(7L, Role.ADMIN);

		Claims claims = Jwts.parser().verifyWith(key).clock(() -> Date.from(NOW)).build()
			.parseSignedClaims(token).getPayload();
		assertThat(claims.getSubject()).isEqualTo("7");
		assertThat(claims.get("role", String.class)).isEqualTo("ADMIN");
		assertThat(claims.getExpiration().toInstant()).isEqualTo(NOW.plus(Duration.ofMinutes(30)));
	}

	@Test
	void 만료_1초_전까지는_쓸_수_있고_만료되면_TOKEN_EXPIRED다() {
		String token = provider.createAccessToken(7L, Role.USER);

		assertThat(providerAt(NOW.plusSeconds(30 * 60 - 1)).getMemberId(token)).isEqualTo(7L);
		assertInvalid(providerAt(NOW.plusSeconds(30 * 60 + 1)), token, CommonErrorCode.TOKEN_EXPIRED);
	}

	@Test
	void 다른_키로_서명한_토큰은_INVALID_TOKEN이다() {
		JwtTokenProvider other = new JwtTokenProvider(Jwts.SIG.HS256.key().build(), Clock.fixed(NOW, ZoneOffset.UTC));

		assertInvalid(provider, other.createAccessToken(7L, Role.USER), CommonErrorCode.INVALID_TOKEN);
	}

	@Test
	void 내용을_바꾼_토큰은_INVALID_TOKEN이다() {
		String[] mine = provider.createAccessToken(7L, Role.USER).split("\\.");
		String[] others = provider.createAccessToken(8L, Role.ADMIN).split("\\.");

		assertInvalid(provider, mine[0] + "." + others[1] + "." + mine[2], CommonErrorCode.INVALID_TOKEN);
	}

	@Test
	void 서명이_없는_토큰은_INVALID_TOKEN이다() {
		String unsigned = Jwts.builder().subject("7").expiration(Date.from(NOW.plusSeconds(60))).compact();

		assertInvalid(provider, unsigned, CommonErrorCode.INVALID_TOKEN);
	}

	@Test
	void 회원_ID가_숫자가_아니면_INVALID_TOKEN이다() {
		String token = Jwts.builder().subject("abc").expiration(Date.from(NOW.plusSeconds(60))).signWith(key).compact();

		assertInvalid(provider, token, CommonErrorCode.INVALID_TOKEN);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {" ", "abc", "a.b.c"})
	void 형식이_틀린_토큰은_INVALID_TOKEN이다(String token) {
		assertInvalid(provider, token, CommonErrorCode.INVALID_TOKEN);
	}

	private void assertInvalid(JwtTokenProvider provider, String token, ErrorCode expected) {
		assertThatThrownBy(() -> provider.getMemberId(token))
			.isInstanceOf(BusinessException.class)
			.extracting(exception -> ((BusinessException)exception).getErrorCode())
			.isEqualTo(expected);
	}
}
