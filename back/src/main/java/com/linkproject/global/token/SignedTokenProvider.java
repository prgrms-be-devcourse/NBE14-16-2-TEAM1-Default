package com.linkproject.global.token;

import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

import javax.crypto.SecretKey;

import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;

/**
 * 회원 ID와 용도를 넣고 서명한 토큰을 만들고 확인한다. DB에 저장하지 않으므로, 한 번 만든 토큰은 만료되기 전까지 취소할 수 없다.
 *
 * <pre>{@code
 * String token = signedTokenProvider.create(SignedTokenPurpose.UNSUBSCRIBE, member.getId());
 *
 * Long memberId = signedTokenProvider.getMemberId(SignedTokenPurpose.UNSUBSCRIBE, token)
 *     .orElseThrow(() -> new BusinessException(...));
 * }</pre>
 *
 * <p>회원 ID를 subject에 넣지 않는다. Access Token은 subject로 회원을 찾으므로, 두 비밀키를 실수로 같게 정해도
 * 서명 토큰으로 로그인할 수 없다. 반대로 Access Token에는 용도가 없어 여기서 거부된다.
 */
public class SignedTokenProvider {

	private static final String PURPOSE_CLAIM = "purpose";
	private static final String MEMBER_ID_CLAIM = "memberId";

	private final SecretKey key;
	private final Clock clock;

	public SignedTokenProvider(SecretKey key, Clock clock) {
		this.key = key;
		this.clock = clock;
	}

	/** 용도에 정해진 유효 시간의 토큰을 만든다. */
	public String create(SignedTokenPurpose purpose, Long memberId) {
		Instant now = clock.instant();
		JwtBuilder builder = Jwts.builder()
			.claim(PURPOSE_CLAIM, purpose.name())
			.claim(MEMBER_ID_CLAIM, memberId)
			.issuedAt(Date.from(now));
		if (purpose.getValidity() != null) {
			builder.expiration(Date.from(now.plus(purpose.getValidity())));
		}
		return builder.signWith(key, Jwts.SIG.HS256).compact();
	}

	/** 토큰의 회원 ID. 토큰이 없거나, 위조·만료됐거나, 용도가 다르면 비어 있다. */
	public Optional<Long> getMemberId(SignedTokenPurpose purpose, String token) {
		try {
			Long memberId = Jwts.parser()
				.verifyWith(key)
				.require(PURPOSE_CLAIM, purpose.name())
				.clock(() -> Date.from(clock.instant()))
				.build()
				.parseSignedClaims(token)
				.getPayload()
				.get(MEMBER_ID_CLAIM, Long.class);
			return Optional.ofNullable(memberId);
		} catch (JwtException | IllegalArgumentException exception) {
			return Optional.empty();
		}
	}
}
