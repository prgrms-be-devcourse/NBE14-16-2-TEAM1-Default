package com.linkproject.member.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.Role;

import jakarta.persistence.LockModeType;

public interface MemberRepository extends JpaRepository<Member, Long> {

	/** 로그인: 이메일로 회원 조회 */
	Optional<Member> findByEmail(String email);

	/** 회원가입: 이메일 중복 확인 (탈퇴 유예 중인 회원의 이메일도 사용 중으로 본다) */
	boolean existsByEmail(String email);

	/** 회원 행을 잠그고 조회한다. 비밀번호를 확인하고 바꾸는 동안 같은 회원의 다른 변경과 토큰 재발급을 기다리게 한다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select m from Member m where m.id = :memberId")
	Optional<Member> findByIdForUpdate(@Param("memberId") Long memberId);

	/** 관리자 계정이 이미 있는지 확인 */
	boolean existsByRole(Role role);
}
