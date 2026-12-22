package com.linkproject.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.auth.entity.RefreshToken;
import com.linkproject.auth.repository.RefreshTokenRepository;
import com.linkproject.member.entity.Member;

import lombok.RequiredArgsConstructor;

/**
 * Refresh Token의 발급을 맡는다. 토큰 원문은 돌려주기만 하고 DB에는 해시만 저장한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RefreshTokenService {

	private static final int TOKEN_BYTES = 32;
	private static final SecureRandom RANDOM = new SecureRandom();

	private final RefreshTokenRepository refreshTokenRepository;

	/** 새 토큰을 저장하고 원문을 돌려준다. 다른 기기의 토큰은 건드리지 않는다. */
	@Transactional
	public String issue(Member member) {
		String token = generate();
		refreshTokenRepository.save(RefreshToken.issue(member, hash(token), LocalDateTime.now()));
		return token;
	}

	private static String generate() {
		byte[] bytes = new byte[TOKEN_BYTES];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	/** 토큰이 충분히 긴 무작위 값이라 BCrypt 없이 SHA-256으로 해시한다. 같은 토큰은 해시가 같아야 DB에서 찾을 수 있다. */
	static String hash(String token) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256을 쓸 수 없습니다.", exception);
		}
	}
}
