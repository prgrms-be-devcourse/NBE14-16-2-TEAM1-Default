package com.linkproject.member.entity;

/**
 * 회원 역할. Spring Security 권한 이름은 {@code ROLE_} + 이름이다 (예: ROLE_USER).
 */
public enum Role {

	USER,
	ADMIN
}
