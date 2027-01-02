package com.linkproject.member.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.SocialAccount;
import com.linkproject.member.entity.SocialProvider;

public interface SocialAccountRepository extends JpaRepository<SocialAccount, Long> {

	/** 소셜 로그인 회원인지 확인 */
	boolean existsByMemberId(Long memberId);

	/** 소셜 로그인: 소셜 서비스의 회원 번호로 회원 조회 */
	@Query("select s.member from SocialAccount s where s.provider = :provider and s.providerUserId = :providerUserId")
	Optional<Member> findMember(@Param("provider") SocialProvider provider,
		@Param("providerUserId") String providerUserId);
}
