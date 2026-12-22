package com.linkproject.link.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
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
import com.linkproject.link.dto.LinkUpdateRequest;
import com.linkproject.link.entity.Link;
import com.linkproject.link.entity.LinkSource;
import com.linkproject.link.event.LinkEnrichRequestedEvent;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.link.util.UrlNormalizer;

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
	private final ApplicationEventPublisher eventPublisher;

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
		Link saved;
		try {
			saved = linkRepository.saveAndFlush(link);
		} catch (DataIntegrityViolationException exception) {
			throw translateDuplicateUrl(exception);
		}
		eventPublisher.publishEvent(new LinkEnrichRequestedEvent(saved.getId(), memberId));
		return LinkDetailResponse.from(saved, LocalDate.now());
	}

	/** 서랍의 링크 목록 (LINK-02). 남의 서랍이면 40420, 허용하지 않은 정렬이면 40000. */
	public PageResponse<LinkSummary> getCollectionLinks(Long memberId, Long collectionId, Boolean read,
		Pageable pageable) {
		collectionService.getMyCollection(memberId, collectionId);
		validateSort(pageable.getSort());

		LocalDate today = LocalDate.now();
		Page<Link> links = linkRepository.findPageByCollectionId(collectionId, read, withIdTieBreaker(pageable));
		return PageResponse.from(links, link -> LinkSummary.from(link, today));
	}

	/** 링크 상세 (LINK-03). 없거나 남의 링크면 40430. 상세를 볼 때 읽음 처리(D-18)는 이 메서드에 넣는다. */
	public LinkDetailResponse getLink(Long memberId, Long linkId) {
		Link link = findMyLink(memberId, linkId);
		return LinkDetailResponse.from(link, LocalDate.now());
	}

	/**
	 * 링크 수정 (LINK-04). 보낸 값만 바꾸고, 없거나 남의 링크면 40430.
	 * URL이 바뀌면 같은 서랍 안 중복을 다시 검사하고(40930), 보강을 처음부터 다시 한다 (커밋 뒤 자동 보강 이벤트 발행).
	 */
	@Transactional
	public LinkDetailResponse update(Long memberId, Long linkId, LinkUpdateRequest request) {
		Link link = findMyLink(memberId, linkId);
		if (request.url() != null && changeUrl(link, request.url())) {
			eventPublisher.publishEvent(new LinkEnrichRequestedEvent(link.getId(), memberId));
		}
		if (request.title() != null) {
			link.changeTitle(request.title());
		}
		if (request.memo() != null) {
			link.changeMemo(request.memo());
		}
		// 수정 시각(updatedAt)은 DB에 반영할 때 채워지므로, 응답을 만들기 전에 반영한다
		try {
			linkRepository.flush();
		} catch (DataIntegrityViolationException exception) {
			throw translateDuplicateUrl(exception);
		} catch (ObjectOptimisticLockingFailureException exception) {
			// 수정하는 사이 다른 요청이 링크를 지웠다
			throw new BusinessException(LinkErrorCode.LINK_NOT_FOUND);
		}
		return LinkDetailResponse.from(link, LocalDate.now());
	}

	/** 링크 삭제 (LINK-05). 휴지통 없이 바로 지운다. 없거나 남의 링크면 40430. */
	@Transactional
	public void delete(Long memberId, Long linkId) {
		deleteLinks(List.of(findMyLink(memberId, linkId)));
		try {
			linkRepository.flush();
		} catch (ObjectOptimisticLockingFailureException exception) {
			// 같은 링크를 동시에 지우면 늦은 요청은 0건을 지운다. 이미 지워진 링크이므로 404로 응답한다
			throw new BusinessException(LinkErrorCode.LINK_NOT_FOUND);
		}
	}

	/**
	 * 링크를 지운다. 일괄 삭제(#25)·서랍 삭제(#23)·탈퇴(#31)도 이 메서드로 지운다.
	 * 알림·브리핑 연결 삭제와 할 일의 링크 연결 끊기(기능 명세 7-4)는 그 테이블이 생기는 이슈에서 여기에 붙인다.
	 */
	@Transactional
	public void deleteLinks(List<Link> links) {
		linkRepository.deleteAll(links);
	}

	/** 자동 보강(#38)이 읽을 링크 URL. 그사이 링크가 삭제되었으면 비어 있다. */
	public Optional<String> findUrlForEnrichment(Long linkId) {
		return linkRepository.findById(linkId).map(Link::getUrl);
	}

	/**
	 * 자동 보강 성공 결과를 저장한다 (#38). 제목을 바꿀지, 추천 서랍을 남길지는 {@link Link}가 정한다.
	 * 보강하는 사이 링크가 삭제되었거나 URL이 바뀌었으면 옛 URL의 결과이므로 저장하지 않는다.
	 *
	 * @param enrichedUrl 보강에 쓴 URL ({@link #findUrlForEnrichment}로 읽은 값)
	 */
	@Transactional
	public void completeEnrichment(Long linkId, String enrichedUrl, String title, String summary,
		String suggestedName) {
		findEnrichTarget(linkId, enrichedUrl)
			.ifPresent(link -> link.completeEnrichment(title, summary, suggestedName));
	}

	/** 자동 보강 실패를 남긴다 (#38). 링크가 삭제되었거나 URL이 바뀌었으면 남기지 않는다. */
	@Transactional
	public void failEnrichment(Long linkId, String enrichedUrl, String reason) {
		findEnrichTarget(linkId, enrichedUrl).ifPresent(link -> link.failEnrichment(reason));
	}

	private Optional<Link> findEnrichTarget(Long linkId, String enrichedUrl) {
		return linkRepository.findById(linkId).filter(link -> link.getUrl().equals(enrichedUrl));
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

	private Link findMyLink(Long memberId, Long linkId) {
		return linkRepository.findByIdAndMemberId(linkId, memberId)
			.orElseThrow(() -> new BusinessException(LinkErrorCode.LINK_NOT_FOUND));
	}

	/**
	 * 정규화한 URL이 지금과 같으면 그대로 두고, 다르면 같은 서랍 안 중복을 검사한 뒤 바꾼다.
	 *
	 * @return URL을 바꿨으면 true
	 */
	private boolean changeUrl(Link link, String url) {
		String urlHash = toUrlHash(url);
		if (urlHash.equals(link.getUrlHash())) {
			return false;
		}
		if (linkRepository.existsByCollectionIdAndUrlHash(link.getCollectionId(), urlHash)) {
			throw new BusinessException(LinkErrorCode.DUPLICATE_LINK_URL);
		}
		link.changeUrl(url, urlHash);
		return true;
	}

	/**
	 * 같은 서랍·같은 URL 유니크 제약에 걸렸으면 409 DUPLICATE_LINK_URL로 바꾼다.
	 * 동시에 들어온 두 요청이 미리 하는 중복 검사를 함께 지나친 경우다. 다른 제약 위반은 그대로 둔다.
	 * DB마다 제약 이름 앞뒤에 스키마·테이블 이름이나 대문자 표기가 붙어서, 대소문자 없이 포함 여부로 본다.
	 */
	static RuntimeException translateDuplicateUrl(DataIntegrityViolationException exception) {
		for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
			if (cause instanceof ConstraintViolationException violation && violation.getConstraintName() != null
				&& violation.getConstraintName().toLowerCase(Locale.ROOT).contains(Link.UK_COLLECTION_URL_HASH)) {
				return new BusinessException(LinkErrorCode.DUPLICATE_LINK_URL);
			}
		}
		return exception;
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
