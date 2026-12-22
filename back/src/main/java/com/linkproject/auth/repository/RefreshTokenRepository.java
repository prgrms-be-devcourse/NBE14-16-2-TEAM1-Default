package com.linkproject.auth.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.linkproject.auth.entity.RefreshToken;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

	/** 재발급할 때 회원 상태도 확인하므로 회원을 함께 조회한다. */
	@Query("select r from RefreshToken r join fetch r.member where r.tokenHash = :tokenHash")
	Optional<RefreshToken> findByTokenHash(@Param("tokenHash") String tokenHash);

	/** 아직 쓰지 않은 토큰만 폐기한다. 같은 토큰으로 동시에 요청하면 한 요청만 1을 받는다. */
	@Modifying
	@Query("update RefreshToken r set r.revokedAt = :now where r.id = :id and r.revokedAt is null")
	int revokeIfUnused(@Param("id") Long id, @Param("now") LocalDateTime now);

	@Modifying
	@Query("delete from RefreshToken r where r.member.id = :memberId")
	int deleteAllByMemberId(@Param("memberId") Long memberId);

	@Modifying
	@Query("delete from RefreshToken r where r.expiresAt <= :now")
	int deleteAllExpired(@Param("now") LocalDateTime now);
}
