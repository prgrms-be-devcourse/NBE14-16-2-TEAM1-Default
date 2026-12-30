package com.linkproject.link.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.service.CollectionService;
import com.linkproject.global.response.PageResponse;
import com.linkproject.link.dto.LinkSearchRequest;
import com.linkproject.link.dto.LinkSummary;
import com.linkproject.link.dto.LinkTagResponse;
import com.linkproject.link.entity.Link;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.link.repository.LinkSpecs;
import com.linkproject.tag.service.LinkTagService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LinkSearchService {

	private final LinkRepository linkRepository;
	private final LinkService linkService;
	private final CollectionService collectionService;
	private final LinkTagService linkTagService;

	public PageResponse<LinkSummary> search(Long memberId, LinkSearchRequest request, Pageable pageable) {
		if (request.collectionId() != null) {
			collectionService.getMyCollection(memberId, request.collectionId());
		}
		linkService.validateSort(pageable.getSort());
		List<Specification<Link>> filters = filters(request);
		if (filters.isEmpty()) {
			return PageResponse.from(Page.empty(pageable));
		}

		Page<Link> links = linkRepository.findAll(
			LinkSpecs.ownedBy(memberId).and(LinkSpecs.notInTrash()).and(Specification.allOf(filters)),
			linkService.withIdTieBreaker(pageable));
		Map<Long, List<LinkTagResponse>> tags = linkTagService.getTags(links.getContent());
		return PageResponse.from(links,
			link -> LinkSummary.from(link, tags.getOrDefault(link.getId(), List.of())));
	}

	private List<Specification<Link>> filters(LinkSearchRequest request) {
		List<Specification<Link>> filters = new ArrayList<>();
		for (String word : request.words()) {
			filters.add(LinkSpecs.word(word));
		}
		if (request.collectionId() != null) {
			filters.add(LinkSpecs.inCollection(request.collectionId()));
		}
		if (request.read() != null) {
			filters.add(LinkSpecs.read(request.read()));
		}
		if (request.savedFrom() != null) {
			filters.add(LinkSpecs.savedFrom(request.savedFrom()));
		}
		return filters;
	}
}
