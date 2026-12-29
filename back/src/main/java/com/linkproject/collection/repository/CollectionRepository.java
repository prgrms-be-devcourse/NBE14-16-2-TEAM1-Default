package com.linkproject.collection.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.linkproject.collection.entity.Collection;

import jakarta.persistence.LockModeType;

/** 회원 조건은 member.id로 건다 (Member를 조회하지 않고 member_id 컬럼만 비교한다). */
public interface CollectionRepository extends JpaRepository<Collection, Long> {

	@Query("select c from Collection c where c.member.id = :memberId and c.isDefault = true")
	Optional<Collection> findDefaultByMemberId(@Param("memberId") Long memberId);

	/** 기본 서랍 행을 잠그고 조회한다. 같은 회원의 서랍 생성과 수정을 한 번에 하나씩 처리할 때 쓴다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from Collection c where c.member.id = :memberId and c.isDefault = true")
	Optional<Collection> findDefaultByMemberIdForUpdate(@Param("memberId") Long memberId);

	/** 내 서랍 수. 기본 서랍도 센다. */
	@Query("select count(c) from Collection c where c.member.id = :memberId")
	long countByMemberId(@Param("memberId") Long memberId);

	/** 서랍 안의 링크 수. 휴지통에 있는 링크는 세지 않는다. */
	@Query("select count(l) from Link l where l.collection.id = :collectionId and l.deletedAt is null")
	long countLinks(@Param("collectionId") Long collectionId);

	/** 남의 서랍은 조회되지 않게 회원 ID를 함께 조건으로 건다. */
	@Query("select c from Collection c where c.id = :id and c.member.id = :memberId")
	Optional<Collection> findByIdAndMemberId(@Param("id") Long id, @Param("memberId") Long memberId);

	/** 내 서랍 행을 잠그고 조회한다. 같은 서랍의 링크 수를 늘리는 요청을 한 번에 하나씩 처리할 때 쓴다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from Collection c where c.id = :id and c.member.id = :memberId")
	Optional<Collection> findByIdAndMemberIdForUpdate(@Param("id") Long id, @Param("memberId") Long memberId);

	/** 내 서랍 중 같은 이름이 있는지. 이름은 대소문자를 구분해 그대로 비교한다 (D-17). */
	@Query("select count(c) > 0 from Collection c where c.member.id = :memberId and c.name = :name")
	boolean existsByMemberIdAndName(@Param("memberId") Long memberId, @Param("name") String name);

	/** 내 서랍 전체. 기본 서랍이 맨 위, 나머지는 최근 생성순 (같은 시각이면 나중에 만든 것이 위). */
	@Query("select c from Collection c where c.member.id = :memberId "
			+ "order by c.isDefault desc, c.createdAt desc, c.id desc")
	List<Collection> findAllByMemberIdOrderByDefaultFirst(@Param("memberId") Long memberId);
}
