package com.linkproject.link.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.linkproject.link.entity.Link;

import jakarta.persistence.LockModeType;

/** 서랍·회원 조건은 collection.id·member.id로 건다 (서랍·회원을 조회하지 않고 FK 컬럼만 비교한다). */
public interface LinkRepository extends JpaRepository<Link, Long> {

	/**
	 * 내 링크 하나 조회. 남의 링크나 없는 링크는 빈 값 (호출하는 쪽에서 LINK_NOT_FOUND로 바꾼다).
	 * 서랍 이름을 응답에 담으므로 collection을 함께 가져온다. 따로 읽으면 그 사이 서랍이 지워졌을 때 서버 오류가 난다.
	 */
	@Query("select l from Link l join fetch l.collection "
		+ "where l.id = :linkId and l.member.id = :memberId and l.deletedAt is null")
	Optional<Link> findByIdAndMemberId(@Param("linkId") Long linkId, @Param("memberId") Long memberId);

	/**
	 * 서랍의 링크 목록 (LINK-02). read가 null이면 전체, true면 읽은 것만, false면 안 읽은 것만.
	 * 서랍 이름을 응답에 담으므로 collection을 함께 가져와 링크마다 서랍을 다시 조회하지 않는다 (N+1 방지).
	 */
	@Query(value = """
		select l from Link l join fetch l.collection
		where l.collection.id = :collectionId and l.deletedAt is null
		and (:read is null or (:read = true and l.readAt is not null) or (:read = false and l.readAt is null))
		""",
		countQuery = """
		select count(l) from Link l
		where l.collection.id = :collectionId and l.deletedAt is null
		and (:read is null or (:read = true and l.readAt is not null) or (:read = false and l.readAt is null))
		""")
	Page<Link> findPageByCollectionId(@Param("collectionId") Long collectionId, @Param("read") Boolean read,
		Pageable pageable);

	/** 서랍의 링크 수. 휴지통의 링크는 세지 않는다. */
	@Query("select count(l) from Link l where l.collection.id = :collectionId and l.deletedAt is null")
	long countActiveByCollectionId(@Param("collectionId") Long collectionId);

	/** 서랍의 링크 중 linkIds에 없는 링크 수. 휴지통의 링크는 세지 않는다. */
	@Query("select count(l) from Link l where l.collection.id = :collectionId and l.deletedAt is null "
		+ "and l.id not in :linkIds")
	long countActiveByCollectionIdExcluding(@Param("collectionId") Long collectionId,
		@Param("linkIds") List<Long> linkIds);

	/** 내 링크 여러 개 조회. 없거나 남의 링크, 휴지통의 링크는 결과에서 빠지므로 부르는 쪽에서 개수를 비교한다. */
	@Query("select l from Link l where l.id in :linkIds and l.member.id = :memberId and l.deletedAt is null")
	List<Link> findAllByIdsAndMemberId(@Param("linkIds") List<Long> linkIds, @Param("memberId") Long memberId);

	/** 내 휴지통 목록 (TRASH-02). 서랍 이름을 응답에 담으므로 collection을 함께 가져온다. */
	@Query(value = """
		select l from Link l join fetch l.collection
		where l.member.id = :memberId and l.deletedAt is not null
		""",
		countQuery = "select count(l) from Link l where l.member.id = :memberId and l.deletedAt is not null")
	Page<Link> findTrashPageByMemberId(@Param("memberId") Long memberId, Pageable pageable);

	/** 내 휴지통에 있는 링크만 조회한다. 없거나 남의 링크, 휴지통에 없는 링크는 결과에서 빠진다. */
	@Query("select l from Link l where l.id in :linkIds and l.member.id = :memberId and l.deletedAt is not null")
	List<Link> findAllInTrash(@Param("linkIds") List<Long> linkIds, @Param("memberId") Long memberId);

	/** 링크를 잠그고 조회한다. 원문에서 가져온 값을 저장할 때 쓰며, 복구했을 때도 보이게 휴지통의 링크도 포함한다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select l from Link l where l.id = :linkId")
	Optional<Link> findByIdForUpdate(@Param("linkId") Long linkId);

	/**
	 * URL을 바꿀 때 설명·썸네일을 비우고 PENDING으로 되돌린다.
	 * 엔티티만 바꾸면 처음 읽은 값과 같은 컬럼은 저장하지 않아서, 그사이 저장된 옛 URL의 결과가 남는다.
	 */
	@Modifying
	@Query("""
		update Link l set l.description = null, l.thumbnailUrl = null,
		l.previewStatus = com.linkproject.link.entity.PreviewStatus.PENDING
		where l.id = :linkId
		""")
	void resetPreview(@Param("linkId") Long linkId);

	/** URL을 바꾸면 수정일도 바뀌므로 수정일로 PENDING이 된 지 얼마나 지났는지 확인한다. 수정일은 바꾸지 않는다. */
	@Modifying
	@Query("""
		update Link l set l.previewStatus = com.linkproject.link.entity.PreviewStatus.FAILED
		where l.previewStatus = com.linkproject.link.entity.PreviewStatus.PENDING and l.updatedAt < :time
		""")
	int failPendingUpdatedBefore(@Param("time") LocalDateTime time);
}
