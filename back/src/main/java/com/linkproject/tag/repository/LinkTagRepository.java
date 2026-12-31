package com.linkproject.tag.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.linkproject.tag.entity.LinkTag;

public interface LinkTagRepository extends JpaRepository<LinkTag, LinkTag.Id> {

	/** 여러 링크에 붙은 태그를 한 번에 가져온다. 대소문자를 구분하지 않는 태그 이름순이다. */
	@Query("select lt from LinkTag lt join fetch lt.tag t where lt.link.id in :linkIds order by t.nameKey")
	List<LinkTag> findAllByLinkIds(@Param("linkIds") Collection<Long> linkIds);

	@Modifying
	@Query("delete from LinkTag lt where lt.link.id in :linkIds")
	void deleteByLinkIds(@Param("linkIds") Collection<Long> linkIds);
}
