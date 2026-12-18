package com.linkproject.collection.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.linkproject.collection.entity.Collection;

/** 회원 조건은 member.id로 건다 (Member를 조회하지 않고 member_id 컬럼만 비교한다). */
public interface CollectionRepository extends JpaRepository<Collection, Long> {

	@Query("select c from Collection c where c.member.id = :memberId and c.isDefault = true")
	Optional<Collection> findDefaultByMemberId(@Param("memberId") Long memberId);

	/** 남의 서랍은 조회되지 않게 회원 ID를 함께 조건으로 건다. */
	@Query("select c from Collection c where c.id = :id and c.member.id = :memberId")
	Optional<Collection> findByIdAndMemberId(@Param("id") Long id, @Param("memberId") Long memberId);
}
