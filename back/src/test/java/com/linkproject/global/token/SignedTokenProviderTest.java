package com.linkproject.global.token;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import io.jsonwebtoken.Jwts;

class SignedTokenProviderTest {

	private static final Instant NOW = Instant.parse("2026-12-28T00:00:00Z");

	private final SecretKey key = Jwts.SIG.HS256.key().build();
	private final SignedTokenProvider provider = providerAt(NOW);

	private SignedTokenProvider providerAt(Instant instant) {
		return new SignedTokenProvider(key, Clock.fixed(instant, ZoneOffset.UTC));
	}

	@ParameterizedTest
	@EnumSource
	void 만든_토큰에서_회원_ID를_꺼낸다(SignedTokenPurpose purpose) {
		assertThat(provider.getMemberId(purpose, provider.create(purpose, 7L))).contains(7L);
	}

	@Test
	void 용도가_다르면_거부한다() {
		String restore = provider.create(SignedTokenPurpose.RESTORE, 7L);
		String unsubscribe = provider.create(SignedTokenPurpose.UNSUBSCRIBE, 7L);

		assertThat(provider.getMemberId(SignedTokenPurpose.UNSUBSCRIBE, restore)).isEmpty();
		assertThat(provider.getMemberId(SignedTokenPurpose.RESTORE, unsubscribe)).isEmpty();
	}

	@Test
	void 복구_토큰은_10분이_지나면_거부한다() {
		String token = provider.create(SignedTokenPurpose.RESTORE, 7L);
		Instant expiration = NOW.plus(Duration.ofMinutes(10));

		assertThat(providerAt(expiration.minusSeconds(1)).getMemberId(SignedTokenPurpose.RESTORE, token)).contains(7L);
		assertThat(providerAt(expiration.plusSeconds(1)).getMemberId(SignedTokenPurpose.RESTORE, token)).isEmpty();
	}

	@Test
	void 수신_거부_토큰은_30일이_지나면_거부한다() {
		String token = provider.create(SignedTokenPurpose.UNSUBSCRIBE, 7L);
		Instant expiration = NOW.plus(Duration.ofDays(30));

		assertThat(providerAt(expiration.minusSeconds(1)).getMemberId(SignedTokenPurpose.UNSUBSCRIBE, token))
			.contains(7L);
		assertThat(providerAt(expiration.plusSeconds(1)).getMemberId(SignedTokenPurpose.UNSUBSCRIBE, token)).isEmpty();
	}

	@Test
	void 다른_비밀키로_서명한_토큰은_거부한다() {
		String forged = new SignedTokenProvider(Jwts.SIG.HS256.key().build(), Clock.fixed(NOW, ZoneOffset.UTC))
			.create(SignedTokenPurpose.UNSUBSCRIBE, 7L);

		assertThat(provider.getMemberId(SignedTokenPurpose.UNSUBSCRIBE, forged)).isEmpty();
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = "not-a-token")
	void 토큰이_없거나_형식이_틀리면_거부한다(String token) {
		assertThat(provider.getMemberId(SignedTokenPurpose.RESTORE, token)).isEmpty();
	}
}
