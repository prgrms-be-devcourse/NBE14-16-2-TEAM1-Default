package com.linkproject.auth.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.linkproject.auth.entity.RefreshToken;
import com.linkproject.member.entity.Member;

import jakarta.persistence.LockModeType;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

	Optional<RefreshToken> findByTokenHash(String tokenHash);

	/**
	 * 회원 행을 잠그고 조회한다. 같은 회원의 재발급과 전체 삭제가 한 번에 하나씩만 실행되게 해서, 삭제하는 동안 새 토큰이 생기지 않게 한다.
	 *
	 * <p>MemberService는 비밀번호 변경(#30)·탈퇴(#32)에서 토큰을 지우려고 이 도메인을 부르게 된다. 서로 부르는 구조가 되지 않게 여기에 둔다.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select m from Member m where m.id = :memberId")
	Optional<Member> findMemberForUpdate(@Param("memberId") Long memberId);

	/**
	 * 아직 쓰지 않은 토큰만 폐기한다. 같은 토큰으로 동시에 요청하면 한 요청만 1을 받는다.
	 * 쿼리로 바꾸면 수정 시각이 자동으로 바뀌지 않으므로 직접 넣는다.
	 */
	@Modifying
	@Query("update RefreshToken r set r.revokedAt = :now, r.updatedAt = :now "
		+ "where r.id = :id and r.revokedAt is null")
	int revokeIfUnused(@Param("id") Long id, @Param("now") LocalDateTime now);

	@Modifying
	@Query("delete from RefreshToken r where r.member.id = :memberId")
	int deleteAllByMemberId(@Param("memberId") Long memberId);

	/** 그 회원의 토큰 중 묶음(family_id)이 같은 토큰을 지운다. family_id에는 인덱스가 없어 회원 조건을 함께 걸어 회원 인덱스를 쓴다. */
	@Modifying
	@Query("delete from RefreshToken r where r.member.id = :memberId and r.familyId = :familyId")
	int deleteAllByMemberIdAndFamilyId(@Param("memberId") Long memberId, @Param("familyId") String familyId);

	@Modifying
	@Query("delete from RefreshToken r where r.expiresAt <= :now")
	int deleteAllExpired(@Param("now") LocalDateTime now);
}
