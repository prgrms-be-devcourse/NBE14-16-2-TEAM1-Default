package com.linkproject.global.token;

import java.time.Duration;

/**
 * 서명 토큰의 용도와 유효 시간. 용도가 다른 토큰은 서로 바꿔 쓸 수 없다.
 */
public enum SignedTokenPurpose {

	/** 소셜 회원의 탈퇴 복구. {@code restoreToken} 쿠키로 전달한다. */
	RESTORE(Duration.ofMinutes(10)),

	/** 이메일 알림 수신 거부. 메일의 링크로 전달하며 만료되지 않는다. */
	UNSUBSCRIBE(null);

	private final Duration validity;

	SignedTokenPurpose(Duration validity) {
		this.validity = validity;
	}

	/** 유효 시간. null이면 만료되지 않는다. */
	public Duration getValidity() {
		return validity;
	}
}
