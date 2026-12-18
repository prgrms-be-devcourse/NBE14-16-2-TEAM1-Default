package com.linkproject.member.entity;

/**
 * 회원 상태. 인증이 필요한 모든 요청에서 확인하며, ACTIVE가 아니면 거부한다.
 */
public enum MemberStatus {

	/** 정상 */
	ACTIVE,

	/** 관리자가 정지. 로그인·토큰 재발급·모든 요청 거부 */
	SUSPENDED,

	/** 탈퇴. 데이터는 삭제하고 이메일·닉네임은 익명화해서 행만 남긴다 */
	WITHDRAWN
}
