package com.linkproject.member.entity;

/**
 * 회원 상태. 인증이 필요한 모든 요청에서 확인하며, ACTIVE가 아니면 거부한다.
 * 탈퇴는 상태가 아니라 {@link Member#isWithdrawn()}으로 확인한다.
 */
public enum MemberStatus {

	/** 정상 */
	ACTIVE,

	/** 관리자가 정지. 로그인·토큰 재발급·모든 요청 거부 */
	SUSPENDED
}
