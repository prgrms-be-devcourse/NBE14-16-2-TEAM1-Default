package com.linkproject.link.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

	/**
	 * 서랍의 링크 목록 (LINK-02). read가 null이면 전체, true면 읽은 것만, false면 안 읽은 것만.
	 * 서랍 이름을 응답에 담으므로 collection을 함께 가져와 링크마다 서랍을 다시 조회하지 않는다 (N+1 방지).
	 */
	@Query(value = """
		select l from Link l join fetch l.collection
		where l.collection.id = :collectionId
		and (:read is null or (:read = true and l.readAt is not null) or (:read = false and l.readAt is null))
		""",
		countQuery = """
		select count(l) from Link l
		where l.collection.id = :collectionId
		and (:read is null or (:read = true and l.readAt is not null) or (:read = false and l.readAt is null))
		""")
	Page<Link> findPageByCollectionId(@Param("collectionId") Long collectionId, @Param("read") Boolean read,
		Pageable pageable);
}
