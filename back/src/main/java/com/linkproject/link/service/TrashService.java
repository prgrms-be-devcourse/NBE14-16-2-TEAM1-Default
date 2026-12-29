package com.linkproject.link.service;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.global.error.BusinessException;
import com.linkproject.global.response.PageResponse;
import com.linkproject.link.dto.TrashLinkResponse;
import com.linkproject.link.entity.Link;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.repository.LinkRepository;

import lombok.RequiredArgsConstructor;

/** 휴지통에 있는 링크를 다룬다. 휴지통으로 옮기는 일은 {@link LinkService#moveToTrash}가 한다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TrashService {

	private static final int BULK_LIMIT = 50;

	/** 최근 삭제순. 함께 삭제해 시각이 같은 링크는 id로 순서를 고정한다. */
	private static final Sort RECENTLY_DELETED = Sort.by(Sort.Direction.DESC, "deletedAt", "id");

	private final LinkRepository linkRepository;
	private final LinkLimitService linkLimitService;

	/** 휴지통 목록 (TRASH-02). 항상 최근 삭제순이고, 요청의 sort는 쓰지 않는다. */
	public PageResponse<TrashLinkResponse> getTrashLinks(Long memberId, Pageable pageable) {
		Pageable recentlyDeleted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), RECENTLY_DELETED);
		return PageResponse.from(linkRepository.findTrashPageByMemberId(memberId, recentlyDeleted),
			TrashLinkResponse::from);
	}

	/**
	 * 링크 복구 (TRASH-03). 하나라도 내 휴지통에 없으면 40430, 서랍 하나라도 가득 차면 40932이고 아무것도 복구하지 않는다.
	 * 서랍은 ID 순서로 잠근다. 여러 서랍을 복구하는 요청이 동시에 와도 서로를 기다리며 멈추지 않게 한다.
	 */
	@Transactional
	public void restore(Long memberId, List<Long> linkIds) {
		List<Link> links = findMyTrashLinks(memberId, linkIds);
		Map<Long, Long> countByCollectionId = links.stream()
			.collect(Collectors.groupingBy(Link::getCollectionId, TreeMap::new, Collectors.counting()));
		countByCollectionId.forEach((collectionId, count) ->
			linkLimitService.lockAndCheck(memberId, collectionId, count.intValue()));
		links.forEach(Link::restore);
	}

	/** 중복을 뺀 링크가 50개를 넘으면 40031, 하나라도 내 휴지통에 없으면 40430. */
	private List<Link> findMyTrashLinks(Long memberId, List<Long> linkIds) {
		List<Long> distinctIds = linkIds.stream().distinct().toList();
		if (distinctIds.size() > BULK_LIMIT) {
			throw new BusinessException(LinkErrorCode.BULK_LIMIT_EXCEEDED);
		}
		List<Link> links = linkRepository.findAllInTrash(distinctIds, memberId);
		if (links.size() != distinctIds.size()) {
			throw new BusinessException(LinkErrorCode.LINK_NOT_FOUND);
		}
		return links;
	}
}
