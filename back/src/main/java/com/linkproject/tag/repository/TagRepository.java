package com.linkproject.tag.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.linkproject.member.entity.Member;
import com.linkproject.tag.dto.TagResponse;
import com.linkproject.tag.entity.Tag;

import jakarta.persistence.LockModeType;

public interface TagRepository extends JpaRepository<Tag, Long> {

	/** 회원 행을 잠그고 조회한다. 같은 회원의 태그 생성·수정·삭제와 링크 연결을 한 번에 하나씩 처리할 때 쓴다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select m from Member m where m.id = :memberId")
	Optional<Member> findMemberForUpdate(@Param("memberId") Long memberId);

	/** 남의 태그는 조회되지 않게 회원 ID를 함께 조건으로 건다. */
	@Query("select t from Tag t where t.id = :tagId and t.member.id = :memberId")
	Optional<Tag> findByIdAndMemberId(@Param("tagId") Long tagId, @Param("memberId") Long memberId);

	/** 여러 태그를 한 번에 조회한다. 없거나 남의 태그는 빠지므로, 부르는 쪽에서 개수를 비교한다. */
	@Query("select t from Tag t where t.id in :tagIds and t.member.id = :memberId")
	List<Tag> findAllByIdsAndMemberId(@Param("tagIds") List<Long> tagIds, @Param("memberId") Long memberId);

	@Query("select t from Tag t where t.member.id = :memberId")
	List<Tag> findAllByMemberId(@Param("memberId") Long memberId);

	/** 내 태그 중 같은 이름이 있는지. nameKey는 {@link Tag#toNameKey}로 만든 값이다. */
	@Query("select count(t) > 0 from Tag t where t.member.id = :memberId and t.nameKey = :nameKey")
	boolean existsByMemberIdAndNameKey(@Param("memberId") Long memberId, @Param("nameKey") String nameKey);

	@Query("select count(t) from Tag t where t.member.id = :memberId")
	long countByMemberId(@Param("memberId") Long memberId);

	/** 태그가 붙은 링크 수. 휴지통에 있는 링크는 세지 않는다. */
	@Query("select count(lt) from LinkTag lt where lt.tag.id = :tagId and lt.link.deletedAt is null")
	long countLinks(@Param("tagId") Long tagId);

	/** 태그를 모든 링크에서 뗀다. 링크는 남고, 휴지통에 있는 링크에서도 떼어진다. */
	@Modifying
	@Query("delete from LinkTag lt where lt.tag.id = :tagId")
	void detachFromLinks(@Param("tagId") Long tagId);

	/** 내 태그와 태그별 링크 수. 링크가 없는 태그도 0으로 나오고, 휴지통에 있는 링크는 세지 않는다. 대소문자를 구분하지 않는 이름순이다. */
	@Query("""
		select new com.linkproject.tag.dto.TagResponse(t.id, t.name, t.color, count(l.id))
		from Tag t
		left join LinkTag lt on lt.tag = t
		left join lt.link l on l.deletedAt is null
		where t.member.id = :memberId
		group by t.id, t.name, t.color, t.nameKey
		order by t.nameKey
		""")
	List<TagResponse> findAllWithLinkCount(@Param("memberId") Long memberId);
}
