package com.linkproject.tag.service;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toSet;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.global.error.BusinessException;
import com.linkproject.link.dto.LinkTagResponse;
import com.linkproject.link.entity.Link;
import com.linkproject.tag.entity.LinkTag;
import com.linkproject.tag.entity.Tag;
import com.linkproject.tag.exception.TagErrorCode;
import com.linkproject.tag.repository.LinkTagRepository;
import com.linkproject.tag.repository.TagRepository;

import lombok.RequiredArgsConstructor;

/** 링크에 붙은 태그 (TAG-02). 링크 추가·수정에서 태그를 붙이고 떼며, 링크를 응답하는 곳에서 태그를 읽을 때 쓴다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LinkTagService {

	private final TagRepository tagRepository;
	private final LinkTagRepository linkTagRepository;

	/**
	 * 링크의 태그를 tagIds로 교체한다. 빈 목록이면 모두 뗀다. 이미 붙어 있던 태그의 연결은 그대로 둔다.
	 * 없거나 남의 태그가 하나라도 있으면 404 TAG_NOT_FOUND.
	 *
	 * <p>태그 삭제나 같은 링크의 다른 수정과 겹치지 않게, 회원 행을 먼저 잠근다.
	 * 서랍도 잠그는 요청은 교착 상태가 생기지 않게 서랍을 먼저 잠근 뒤에 부른다.
	 *
	 * @param link   저장된 내 링크
	 * @param tagIds 중복을 제거한 태그 ID
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void replaceTags(Link link, List<Long> tagIds) {
		tagRepository.findMemberForUpdate(link.getMemberId());
		List<Tag> tags = tagRepository.findAllByIdsAndMemberId(tagIds, link.getMemberId());
		if (tags.size() != tagIds.size()) {
			throw new BusinessException(TagErrorCode.TAG_NOT_FOUND);
		}

		List<LinkTag> attached = linkTagRepository.findAllByLinkIds(List.of(link.getId()));
		Set<Long> attachedIds = attached.stream().map(linkTag -> linkTag.getId().tagId()).collect(toSet());
		linkTagRepository.deleteAll(attached.stream()
			.filter(linkTag -> !tagIds.contains(linkTag.getId().tagId()))
			.toList());
		linkTagRepository.saveAll(tags.stream()
			.filter(tag -> !attachedIds.contains(tag.getId()))
			.map(tag -> LinkTag.create(link, tag))
			.toList());
	}

	/** 링크를 완전히 지우기 전에 태그 연결을 지운다. 태그는 남는다. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void deleteByLinkIds(List<Long> linkIds) {
		linkTagRepository.deleteByLinkIds(linkIds);
	}

	/** 링크 하나에 붙은 태그. 이름순이고, 없으면 빈 목록이다. */
	public List<LinkTagResponse> getTags(Link link) {
		return getTags(List.of(link)).getOrDefault(link.getId(), List.of());
	}

	/** 링크 ID별 태그. 링크가 여러 개여도 쿼리는 한 번만 나간다. 태그가 없는 링크는 들어 있지 않다. */
	public Map<Long, List<LinkTagResponse>> getTags(List<Link> links) {
		if (links.isEmpty()) {
			return Map.of();
		}
		return linkTagRepository.findAllByLinkIds(links.stream().map(Link::getId).toList()).stream()
			.collect(groupingBy(linkTag -> linkTag.getId().linkId(),
				mapping(linkTag -> LinkTagResponse.from(linkTag.getTag()), toList())));
	}
}
