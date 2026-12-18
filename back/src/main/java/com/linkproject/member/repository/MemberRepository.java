package com.linkproject.member.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.linkproject.member.entity.Member;

public interface MemberRepository extends JpaRepository<Member, Long> {

	/** 로그인: 이메일로 회원 조회 */
	Optional<Member> findByEmail(String email);

	/** 회원가입: 이메일 중복 확인 (탈퇴 회원의 이메일은 익명화되어 있어 걸리지 않는다) */
	boolean existsByEmail(String email);
}
