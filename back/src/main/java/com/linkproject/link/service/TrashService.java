package com.linkproject.link.service;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.global.error.BusinessException;
import com.linkproject.global.response.PageResponse;
import com.linkproject.link.dto.TrashLinkResponse;
import com.linkproject.link.entity.Link;
import com.linkproject.link.event.LinksDeletedEvent;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.tag.service.LinkTagService;

import lombok.RequiredArgsConstructor;

/** 휴지통에 있는 링크를 다룬다. 휴지통으로 옮기는 일은 {@link LinkService#moveToTrash}가 한다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TrashService {

	/** 최근 삭제순. 함께 삭제해 시각이 같은 링크는 id로 순서를 고정한다. */
	private static final Sort RECENTLY_DELETED = Sort.by(Sort.Direction.DESC, "deletedAt", "id");

	/** 한 번에 지우는 링크 수. 휴지통에는 개수 제한이 없어서, 쿼리 하나에 ID가 너무 많이 들어가지 않게 나눈다. */
	private static final int DELETE_CHUNK_SIZE = 1000;

	private final LinkRepository linkRepository;
	private final LinkLimitService linkLimitService;
	private final LinkTagService linkTagService;
	private final ApplicationEventPublisher eventPublisher;

	/** 휴지통 목록 (TRASH-02). 항상 최근 삭제순이고, 요청의 sort는 쓰지 않는다. */
	public PageResponse<TrashLinkResponse> getTrashLinks(Long memberId, Pageable pageable) {
		Pageable recentlyDeleted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), RECENTLY_DELETED);
		return PageResponse.from(linkRepository.findTrashPageByMemberId(memberId, recentlyDeleted),
			TrashLinkResponse::from);
	}

	/**
	 * 링크 복구 (TRASH-03). 하나라도 내 휴지통에 없으면 40430, 서랍 하나라도 가득 차면 40932이고 아무것도 복구하지 않는다.
	 * 서랍은 ID 순서로 잠근다. 여러 서랍을 복구하는 요청이 동시에 와도 서로를 기다리며 멈추지 않게 한다.
	 *
	 * @param linkIds 중복을 제거한 링크 ID
	 */
	@Transactional
	public void restore(Long memberId, List<Long> linkIds) {
		List<Link> links = findMyTrashLinks(memberId, linkIds);
		Map<Long, List<Long>> idsByCollectionId = links.stream()
			.collect(Collectors.groupingBy(Link::getCollectionId, TreeMap::new,
				Collectors.mapping(Link::getId, Collectors.toList())));
		idsByCollectionId.forEach((collectionId, ids) -> linkLimitService.lockAndCheck(memberId, collectionId, ids));
		// 영구 삭제와 겹쳐 그사이 지워졌으면 40430. 같은 복구 요청이 두 번 온 것은 둘 다 성공한다
		checkAllFound(linkIds, linkRepository.findAllByIdsForUpdate(linkIds, memberId));
		links.forEach(Link::restore);
	}

	/**
	 * 영구 삭제 (TRASH-04). 링크가 50개를 넘으면 40031, 하나라도 내 휴지통에 없으면 40430이고 아무것도 지우지 않는다.
	 *
	 * @param linkIds 중복을 제거한 링크 ID
	 */
	@Transactional
	public void delete(Long memberId, List<Long> linkIds) {
		linkLimitService.checkBulkSize(linkIds);
		checkAllFound(linkIds, linkRepository.findAllInTrashForUpdate(linkIds, memberId));
		deletePermanently(linkIds);
	}

	/** 휴지통 비우기 (TRASH-05). 내 휴지통의 링크를 개수 제한 없이 모두 지운다. 비어 있어도 성공한다. */
	@Transactional
	public void empty(Long memberId) {
		deletePermanently(linkRepository.findTrashByMemberIdForUpdate(memberId).stream().map(Link::getId).toList());
	}

	/** 링크를 참조하는 행(태그 연결, 알림 연결)을 먼저 지우고 링크를 지운다. 태그는 남는다. */
	private void deletePermanently(List<Long> linkIds) {
		for (int from = 0; from < linkIds.size(); from += DELETE_CHUNK_SIZE) {
			List<Long> chunk = linkIds.subList(from, Math.min(from + DELETE_CHUNK_SIZE, linkIds.size()));
			linkTagService.deleteByLinkIds(chunk);
			eventPublisher.publishEvent(new LinksDeletedEvent(chunk));
			linkRepository.deleteByIds(chunk);
		}
	}

	/** 링크가 50개를 넘으면 40031, 하나라도 내 휴지통에 없으면 40430. */
	private List<Link> findMyTrashLinks(Long memberId, List<Long> linkIds) {
		linkLimitService.checkBulkSize(linkIds);
		List<Link> links = linkRepository.findAllInTrash(linkIds, memberId);
		checkAllFound(linkIds, links);
		return links;
	}

	private void checkAllFound(List<Long> linkIds, List<Link> links) {
		if (links.size() != linkIds.size()) {
			throw new BusinessException(LinkErrorCode.LINK_NOT_FOUND);
		}
	}
}
