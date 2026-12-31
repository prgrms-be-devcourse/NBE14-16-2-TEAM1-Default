package com.linkproject.link.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.service.CollectionService;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.CommonErrorCode;
import com.linkproject.global.error.FieldErrorsContent;
import com.linkproject.global.error.FieldErrorsContent.FieldErrorItem;
import com.linkproject.global.response.PageResponse;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkDetailResponse;
import com.linkproject.link.dto.LinkSummary;
import com.linkproject.link.dto.LinkTagResponse;
import com.linkproject.link.dto.LinkUpdateRequest;
import com.linkproject.link.entity.Link;
import com.linkproject.link.event.LinkPreviewRequestedEvent;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.preview.PageFetchResult;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.link.util.UrlNormalizer;
import com.linkproject.tag.service.LinkTagService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LinkService {

	/** 목록 정렬은 최신순·오래된순·이름순만 허용한다 (LINK-02). */
	private static final Set<String> ALLOWED_SORTS = Set.of("createdAt,DESC", "createdAt,ASC", "title,ASC");

	/** 허용하지 않은 정렬로 요청했을 때 fieldErrors에 담는 내용. */
	private static final FieldErrorsContent INVALID_SORT = new FieldErrorsContent(List.of(
		new FieldErrorItem("sort", "정렬은 createdAt,desc·createdAt,asc·title,asc 중 하나만 사용할 수 있습니다.")));

	private final LinkRepository linkRepository;
	private final CollectionService collectionService;
	private final LinkLimitService linkLimitService;
	private final LinkTagService linkTagService;
	private final ApplicationEventPublisher eventPublisher;

	/**
	 * 링크 추가 (LINK-01). 서랍을 고르지 않으면 미분류 서랍에 저장하고, 서랍이 가득 차면 40932.
	 * 없거나 남의 태그가 있으면 40480이고 링크도 저장하지 않는다.
	 */
	@Transactional
	public LinkSummary create(Long memberId, LinkCreateRequest request) {
		validateUrl(request.url());
		Long collectionId = request.collectionId() == null
			? collectionService.getDefaultCollection(memberId).getId()
			: request.collectionId();
		Collection collection = linkLimitService.lockAndCheck(memberId, collectionId, 1);

		Link saved = linkRepository.save(
			Link.create(collection.getMember(), collection, request.url(), request.title(), request.memo()));
		if (request.tagIds() != null && !request.tagIds().isEmpty()) {
			linkTagService.replaceTags(saved, request.tagIds());
		}
		eventPublisher.publishEvent(new LinkPreviewRequestedEvent(saved.getId()));
		return LinkSummary.from(saved, linkTagService.getTags(saved));
	}

	/** 서랍의 링크 목록 (LINK-02). 남의 서랍이면 40420, 허용하지 않은 정렬이면 40000. */
	public PageResponse<LinkSummary> getCollectionLinks(Long memberId, Long collectionId, Boolean read,
		Pageable pageable) {
		collectionService.getMyCollection(memberId, collectionId);
		validateSort(pageable.getSort());

		Page<Link> links = linkRepository.findPageByCollectionId(collectionId, read, withIdTieBreaker(pageable));
		Map<Long, List<LinkTagResponse>> tags = linkTagService.getTags(links.getContent());
		return PageResponse.from(links,
			link -> LinkSummary.from(link, tags.getOrDefault(link.getId(), List.of())));
	}

	/** 링크 상세 (LINK-03). 없거나 남의 링크면 40430. */
	public LinkDetailResponse getLink(Long memberId, Long linkId) {
		Link link = findMyLink(memberId, linkId);
		return LinkDetailResponse.from(link, linkTagService.getTags(link));
	}

	/**
	 * 링크 수정 (LINK-04). 보낸 값만 바꾸고, 없거나 남의 링크면 40430, 없거나 남의 태그가 있으면 40480.
	 * 태그만 바꾸면 수정일은 그대로다.
	 * URL이 바뀌면 설명·썸네일을 비우고 커밋 뒤에 다시 가져온다.
	 * 서랍을 옮길 때(LINK-06) 내 서랍이 아니면 40420, 가득 찼으면 40932이고 다른 값도 바뀌지 않는다.
	 */
	@Transactional
	public LinkDetailResponse update(Long memberId, Long linkId, LinkUpdateRequest request) {
		Link link = findMyLink(memberId, linkId);
		if (request.collectionId() != null && !request.collectionId().equals(link.getCollectionId())) {
			link.moveTo(linkLimitService.lockAndCheck(memberId, request.collectionId(), List.of(linkId)));
		}
		// 태그는 회원을, URL은 링크를 잠근다. 다른 수정과 잠그는 순서가 엇갈리지 않게 태그를 먼저 바꾼다
		if (request.tagIds() != null) {
			linkTagService.replaceTags(link, request.tagIds());
		}
		// 제목을 먼저 바꿔야, 지금 제목을 새 URL과 함께 보내도 자동 제목이 유지된다
		if (request.title() != null) {
			link.changeTitle(request.title());
		}
		if (request.url() != null && changeUrl(link, request.url())) {
			eventPublisher.publishEvent(new LinkPreviewRequestedEvent(link.getId()));
		}
		if (request.memo() != null) {
			link.changeMemo(request.memo());
		}
		return LinkDetailResponse.from(link, linkTagService.getTags(link));
	}

	/** 링크 삭제 (LINK-05). 휴지통으로 옮긴다. 없거나 남의 링크, 이미 휴지통에 있는 링크면 40430. */
	@Transactional
	public void delete(Long memberId, Long linkId) {
		moveToTrash(List.of(findMyLink(memberId, linkId)));
	}

	/**
	 * 일괄 이동 (LINK-11). 50개를 넘으면 40031, 하나라도 없거나 남의 링크면 40430, 내 서랍이 아니면 40420,
	 * 서랍이 가득 차면 40932이고 아무것도 옮기지 않는다.
	 *
	 * @param linkIds 중복을 제거한 링크 ID
	 */
	@Transactional
	public void bulkMove(Long memberId, List<Long> linkIds, Long collectionId) {
		List<Link> links = findMyLinks(memberId, linkIds);
		Collection collection = linkLimitService.lockAndCheck(memberId, collectionId, linkIds);
		links.forEach(link -> link.moveTo(collection));
	}

	/**
	 * 일괄 삭제 (LINK-12). 휴지통으로 옮긴다. 50개를 넘으면 40031, 하나라도 없거나 남의 링크면 40430이고 아무것도 지우지 않는다.
	 *
	 * @param linkIds 중복을 제거한 링크 ID
	 */
	@Transactional
	public void bulkDelete(Long memberId, List<Long> linkIds) {
		moveToTrash(findMyLinks(memberId, linkIds));
	}

	/**
	 * 링크를 휴지통으로 옮긴다. 일괄 삭제(#25)·서랍 삭제(#23)도 이 메서드를 쓴다.
	 * 휴지통으로 옮길 때 함께 하는 알림 정리(#114)도 여기에 붙인다.
	 *
	 * @param links 같은 트랜잭션에서 조회한 링크. 내 링크인지는 부르는 쪽에서 먼저 확인한다
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void moveToTrash(List<Link> links) {
		LocalDateTime now = LocalDateTime.now();
		links.forEach(link -> link.moveToTrash(now));
	}

	/** 제목·설명·썸네일을 가져올 링크 URL. 그사이 링크가 삭제되었으면 비어 있다. */
	public Optional<String> findUrlForPreview(Long linkId) {
		return linkRepository.findById(linkId).map(Link::getUrl);
	}

	/**
	 * 가져온 제목·설명·썸네일을 저장한다 (LINK-14). 제목을 바꿀지는 {@link Link}가 정한다.
	 * 가져오는 사이 링크가 삭제되었거나 URL이 바뀌었으면 옛 URL의 결과이므로 저장하지 않는다.
	 *
	 * @param fetchedUrl 가져온 URL ({@link #findUrlForPreview}로 읽은 값)
	 */
	@Transactional
	public void completePreview(Long linkId, String fetchedUrl, PageFetchResult page) {
		findPreviewTarget(linkId, fetchedUrl).ifPresent(
			link -> link.completePreview(page.title(), page.description(), page.thumbnailUrl()));
	}

	/** 원문을 가져오지 못했다고 남긴다. 링크가 삭제되었거나 URL이 바뀌었으면 남기지 않는다. */
	@Transactional
	public void failPreview(Long linkId, String fetchedUrl) {
		findPreviewTarget(linkId, fetchedUrl).ifPresent(Link::failPreview);
	}

	/**
	 * 오래 PENDING인 링크를 FAILED로 바꾼다. 서버가 꺼졌거나 대기열이 가득 차서 가져오지 못한 링크다.
	 *
	 * @param limit 저장하거나 고친 지 이만큼 지나면 바꾼다
	 * @return 바꾼 링크 수
	 */
	@Transactional
	public int failStalePreviews(Duration limit) {
		return linkRepository.failPendingUpdatedBefore(LocalDateTime.now().minus(limit));
	}

	/** 확인한 뒤 저장하기 전에 URL이 바뀌지 않게 링크를 잠그고 읽는다. */
	private Optional<Link> findPreviewTarget(Long linkId, String fetchedUrl) {
		return linkRepository.findByIdForUpdate(linkId).filter(link -> link.getUrl().equals(fetchedUrl));
	}

	/**
	 * 정렬 값이 같은 링크(같은 제목·같은 생성 시각)의 순서를 id로 고정한다.
	 * 그래야 페이지를 넘길 때 같은 링크가 겹치거나 빠지지 않는다. 방향은 첫 정렬과 같게 한다.
	 */
	private Pageable withIdTieBreaker(Pageable pageable) {
		Sort sort = pageable.getSort().isSorted() ? pageable.getSort() : Sort.by(Sort.Direction.DESC, "createdAt");
		Sort.Direction direction = sort.iterator().next().getDirection();
		return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort.and(Sort.by(direction, "id")));
	}

	private void validateSort(Sort sort) {
		if (sort.stream().count() > 1) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, INVALID_SORT);
		}
		for (Sort.Order order : sort) {
			if (!ALLOWED_SORTS.contains(order.getProperty() + "," + order.getDirection().name())) {
				throw new BusinessException(CommonErrorCode.INVALID_INPUT, INVALID_SORT);
			}
		}
	}

	public Link findMyLink(Long memberId, Long linkId) {
		return linkRepository.findByIdAndMemberId(linkId, memberId)
			.orElseThrow(() -> new BusinessException(LinkErrorCode.LINK_NOT_FOUND));
	}

	private List<Link> findMyLinks(Long memberId, List<Long> linkIds) {
		linkLimitService.checkBulkSize(linkIds);
		List<Link> links = linkRepository.findAllByIdsAndMemberId(linkIds, memberId);
		if (links.size() != linkIds.size()) {
			throw new BusinessException(LinkErrorCode.LINK_NOT_FOUND);
		}
		return links;
	}

	/**
	 * URL이 지금과 같으면 그대로 두고, 다르면 바꾼다.
	 *
	 * @return URL을 바꿨으면 true
	 */
	private boolean changeUrl(Link link, String url) {
		validateUrl(url);
		if (link.getUrl().equals(url.strip())) {
			return false;
		}
		link.changeUrl(url);
		linkRepository.resetPreview(link.getId());
		return true;
	}

	/** http·https가 아니거나 호스트가 잘못된 URL은 INVALID_URL(40030)로 바꾼다. */
	private void validateUrl(String url) {
		try {
			UrlNormalizer.validate(url);
		} catch (IllegalArgumentException exception) {
			throw new BusinessException(LinkErrorCode.INVALID_URL);
		}
	}
}
