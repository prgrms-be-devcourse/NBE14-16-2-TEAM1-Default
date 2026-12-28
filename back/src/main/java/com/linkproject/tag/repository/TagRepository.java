package com.linkproject.tag.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.linkproject.member.entity.Member;
import com.linkproject.tag.dto.TagResponse;
import com.linkproject.tag.entity.Tag;

import jakarta.persistence.LockModeType;

public interface TagRepository extends JpaRepository<Tag, Long> {

	/** 회원 행을 잠그고 조회한다. 같은 회원의 태그 생성을 한 번에 하나씩 처리할 때 쓴다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select m from Member m where m.id = :memberId")
	Optional<Member> findMemberForUpdate(@Param("memberId") Long memberId);

	/** 내 태그 중 같은 이름이 있는지. nameKey는 {@link Tag#toNameKey}로 만든 값이다. */
	@Query("select count(t) > 0 from Tag t where t.member.id = :memberId and t.nameKey = :nameKey")
	boolean existsByMemberIdAndNameKey(@Param("memberId") Long memberId, @Param("nameKey") String nameKey);

	@Query("select count(t) from Tag t where t.member.id = :memberId")
	long countByMemberId(@Param("memberId") Long memberId);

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
