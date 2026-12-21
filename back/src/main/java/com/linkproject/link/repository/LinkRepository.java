package com.linkproject.link.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.linkproject.link.entity.Link;

/** 서랍·회원 조건은 collection.id·member.id로 건다 (서랍·회원을 조회하지 않고 FK 컬럼만 비교한다). */
public interface LinkRepository extends JpaRepository<Link, Long> {

	/** 같은 서랍에 같은 URL(정규화 기준)이 이미 있는지. 링크 추가·수정·이동의 중복 검사에 쓴다. */
	@Query("select count(l) > 0 from Link l where l.collection.id = :collectionId and l.urlHash = :urlHash")
	boolean existsByCollectionIdAndUrlHash(@Param("collectionId") Long collectionId, @Param("urlHash") String urlHash);

	/** 내 링크 하나 조회. 남의 링크나 없는 링크는 빈 값 (호출하는 쪽에서 LINK_NOT_FOUND로 바꾼다). */
	@Query("select l from Link l where l.id = :linkId and l.member.id = :memberId")
	Optional<Link> findByIdAndMemberId(@Param("linkId") Long linkId, @Param("memberId") Long memberId);
}
