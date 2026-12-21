package com.linkproject.link.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.service.CollectionService;
import com.linkproject.global.error.BusinessException;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkDetailResponse;
import com.linkproject.link.entity.Link;
import com.linkproject.link.entity.LinkSource;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.link.util.UrlNormalizer;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LinkService {

	private final LinkRepository linkRepository;
	private final CollectionService collectionService;

	/** 링크 추가 (LINK-01). 서랍을 고르지 않으면 미분류 서랍에 저장한다. */
	@Transactional
	public LinkDetailResponse create(Long memberId, LinkCreateRequest request) {
		Collection collection = request.collectionId() == null
			? collectionService.getDefaultCollection(memberId)
			: collectionService.getMyCollection(memberId, request.collectionId());

		String urlHash = toUrlHash(request.url());
		if (linkRepository.existsByCollectionIdAndUrlHash(collection.getId(), urlHash)) {
			throw new BusinessException(LinkErrorCode.DUPLICATE_LINK_URL);
		}

		Link link = Link.create(collection.getMember(), collection, request.url(), urlHash,
			request.title(), request.memo(), LinkSource.MANUAL);
		return LinkDetailResponse.from(linkRepository.save(link));
	}

	/** http·https가 아니거나 호스트가 잘못된 URL은 INVALID_URL(40030)로 바꾼다. */
	private String toUrlHash(String url) {
		try {
			return UrlNormalizer.hash(url);
		} catch (IllegalArgumentException exception) {
			throw new BusinessException(LinkErrorCode.INVALID_URL);
		}
	}
}
