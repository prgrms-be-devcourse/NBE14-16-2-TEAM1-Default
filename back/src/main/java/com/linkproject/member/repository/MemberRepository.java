package com.linkproject.member.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.Role;

public interface MemberRepository extends JpaRepository<Member, Long> {

	/** 로그인: 이메일로 회원 조회 */
	Optional<Member> findByEmail(String email);

	/** 회원가입: 이메일 중복 확인 (탈퇴 유예 중인 회원의 이메일도 사용 중으로 본다) */
	boolean existsByEmail(String email);

	/** 관리자 계정이 이미 있는지 확인 */
	boolean existsByRole(Role role);
}
