package com.linkproject.ai.enrich;

import java.util.Optional;

import org.springframework.stereotype.Service;

import com.linkproject.ai.fetch.PageFetchResult;
import com.linkproject.ai.fetch.PageFetcher;
import com.linkproject.link.service.LinkService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 링크 자동 보강. 페이지를 가져와 비워 둔 제목을 채운다.
 *
 * <ul>
 *   <li>페이지 가져오기는 트랜잭션 밖에서 하고, 결과 저장만 {@link LinkService}의 짧은 트랜잭션으로 한다</li>
 *   <li>링크는 링크 도메인의 {@link LinkService}로만 읽고 쓴다 (다른 도메인의 Repository를 직접 쓰지 않는다)</li>
 *   <li>실패해도 예외를 밖으로 던지지 않고 링크를 FAILED로 남긴다. 사유는 로그에만 남기고 링크는 지우지 않는다</li>
 *   <li>제목을 실제로 바꿀지는 링크가 정한다 (사용자가 넣은 제목은 그대로)</li>
 *   <li>보강하는 사이 링크가 삭제되었거나 URL이 바뀌었으면 결과를 버린다. 바뀐 URL은 새 이벤트로 다시 보강한다</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LinkEnrichService {

	private final LinkService linkService;
	private final PageFetcher pageFetcher;

	/**
	 * 링크 하나를 보강한다. 링크 저장·URL 변경 트랜잭션이 커밋된 뒤 {@link LinkEnrichListener}가 별도 스레드에서 부른다.
	 *
	 * @param linkId 보강할 링크
	 */
	public void enrich(Long linkId) {
		Optional<String> url = linkService.findUrlForEnrichment(linkId);
		if (url.isEmpty()) {
			log.info("보강할 링크가 없습니다 (삭제됨): linkId={}", linkId);
			return;
		}
		try {
			enrichUrl(linkId, url.get());
		} catch (RuntimeException exception) {
			log.error("링크 자동 보강 중 예상하지 못한 오류: linkId={}", linkId, exception);
			linkService.failEnrichment(linkId, url.get());
		}
	}

	private void enrichUrl(Long linkId, String url) {
		PageFetchResult page = pageFetcher.fetch(url);
		if (!page.isSuccess()) {
			log.info("자동 보강 실패: linkId={}, reason={}", linkId, page.failure().getDescription());
			linkService.failEnrichment(linkId, url);
			return;
		}
		linkService.completeEnrichment(linkId, url, page.title());
	}
}
