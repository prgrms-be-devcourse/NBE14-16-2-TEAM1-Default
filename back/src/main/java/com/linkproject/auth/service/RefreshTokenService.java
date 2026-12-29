package com.linkproject.auth.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.auth.entity.RefreshToken;
import com.linkproject.auth.exception.AuthErrorCode;
import com.linkproject.auth.policy.MemberStatusPolicy;
import com.linkproject.auth.repository.RefreshTokenRepository;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.token.TokenHasher;
import com.linkproject.member.entity.Member;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Refresh Token의 발급·교체·삭제를 맡는다. 토큰 원문은 돌려주기만 하고 DB에는 해시만 저장한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RefreshTokenService {

	private static final int TOKEN_BYTES = 32;
	private static final SecureRandom RANDOM = new SecureRandom();

	private final RefreshTokenRepository refreshTokenRepository;
	private final TokenHasher tokenHasher;

	/** 새 묶음(family_id)의 토큰을 저장하고 원문을 돌려준다. 다른 기기의 토큰은 건드리지 않는다. */
	@Transactional
	public String issue(Member member) {
		String token = generate();
		refreshTokenRepository.save(RefreshToken.issue(member, tokenHasher.hash(token), LocalDateTime.now()));
		return token;
	}

	/**
	 * 받은 토큰을 폐기하고 묶음(family_id)이 같은 새 토큰을 발급한다 (Rotation).
	 *
	 * <p>이미 폐기한 토큰이 다시 오면 탈취로 보고 그 회원의 토큰을 모두 지운다. 폐기만 하면 다른 기기에 남은 토큰도
	 * "폐기된 토큰"이 되어, 회원이 다시 로그인한 뒤 그 기기가 재발급을 요청할 때 새 로그인까지 끊긴다.
	 *
	 * <p>회원 행을 잠근 뒤에 상태를 확인하므로, 재발급하는 동안 정지되거나 토큰이 지워져도 새 토큰이 남지 않는다.
	 *
	 * <p>예외를 던져도 토큰 삭제는 커밋돼야 하므로 BusinessException에는 롤백하지 않는다.
	 */
	@Transactional(noRollbackFor = BusinessException.class)
	public RotatedToken rotate(String token) {
		LocalDateTime now = LocalDateTime.now();
		RefreshToken current = Optional.ofNullable(token)
			.flatMap(value -> refreshTokenRepository.findByTokenHash(tokenHasher.hash(value)))
			.filter(found -> !found.isExpired(now))
			.orElseThrow(() -> new BusinessException(AuthErrorCode.INVALID_REFRESH_TOKEN));

		Member member = refreshTokenRepository.findMemberForUpdate(current.getMember().getId())
			.orElseThrow(() -> new BusinessException(AuthErrorCode.INVALID_REFRESH_TOKEN));
		if (current.getRevokedAt() != null) {
			throw rejectReused(member);
		}
		MemberStatusPolicy.checkUsable(member);
		if (refreshTokenRepository.revokeIfUnused(current.getId(), now) == 0) {
			// 조회한 뒤에 행이 지워졌으면(로그아웃·비밀번호 변경) 재사용이 아니다
			if (!refreshTokenRepository.existsById(current.getId())) {
				throw new BusinessException(AuthErrorCode.INVALID_REFRESH_TOKEN);
			}
			throw rejectReused(member);
		}
		String next = generate();
		refreshTokenRepository.save(current.next(tokenHasher.hash(next), now));
		return new RotatedToken(member, next);
	}

	/** 그 회원의 토큰을 모두 지운다. 모든 기기에서 다시 로그인해야 한다. */
	@Transactional
	public int deleteAll(Long memberId) {
		refreshTokenRepository.findMemberForUpdate(memberId);
		return refreshTokenRepository.deleteAllByMemberId(memberId);
	}

	/**
	 * 토큰과 묶음(family_id)이 같은 토큰을 모두 지운다. 그 기기에서만 로그아웃된다.
	 *
	 * <p>이미 폐기되거나 만료된 토큰이어도 그 묶음만 지우고 탈취로 보지 않는다. 등록되지 않은 토큰이면 아무것도 하지 않는다.
	 * 회원 행을 먼저 잠그므로, 같은 기기의 재발급과 겹쳐도 새 토큰이 남지 않는다.
	 */
	@Transactional
	public void deleteFamily(String token) {
		Optional.ofNullable(token)
			.flatMap(value -> refreshTokenRepository.findByTokenHash(tokenHasher.hash(value)))
			.ifPresent(found -> {
				Long memberId = found.getMember().getId();
				refreshTokenRepository.findMemberForUpdate(memberId);
				refreshTokenRepository.deleteAllByMemberIdAndFamilyId(memberId, found.getFamilyId());
			});
	}

	/** 만료된 토큰을 지우고 지운 개수를 돌려준다. */
	@Transactional
	public int deleteExpired() {
		return refreshTokenRepository.deleteAllExpired(LocalDateTime.now());
	}

	private BusinessException rejectReused(Member member) {
		int deleted = deleteAll(member.getId());
		log.warn("폐기된 Refresh Token이 다시 와서 회원의 토큰을 모두 지웠습니다. (memberId={}, {}개)", member.getId(), deleted);
		return new BusinessException(AuthErrorCode.REFRESH_TOKEN_REUSED);
	}

	/** 교체한 토큰의 주인과 새 토큰 원문 */
	public record RotatedToken(Member member, String token) {
	}

	private static String generate() {
		byte[] bytes = new byte[TOKEN_BYTES];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}
}
