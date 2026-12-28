package com.linkproject.auth.policy;

import com.linkproject.auth.exception.AuthErrorCode;
import com.linkproject.global.error.BusinessException;
import com.linkproject.member.entity.Member;

/**
 * 회원이 서비스를 쓸 수 있는 상태인지 확인한다. JWT 필터, 로그인, 토큰 재발급이 함께 쓴다.
 */
public final class MemberStatusPolicy {

	private MemberStatusPolicy() {
	}

	/**
	 * 탈퇴 유예(WITHDRAWAL_PENDING)를 정지(USER_SUSPENDED)보다 먼저 확인한다. 둘 다 해당하면 탈퇴 유예로 응답한다.
	 */
	public static void checkUsable(Member member) {
		if (member.isWithdrawn()) {
			throw new BusinessException(AuthErrorCode.WITHDRAWAL_PENDING);
		}
		if (member.isSuspended()) {
			throw new BusinessException(AuthErrorCode.USER_SUSPENDED);
		}
	}
}
