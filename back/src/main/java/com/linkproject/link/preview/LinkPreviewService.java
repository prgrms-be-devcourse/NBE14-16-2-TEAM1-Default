package com.linkproject.link.preview;

import java.util.Optional;

import org.springframework.stereotype.Service;

import com.linkproject.link.service.LinkService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 원문의 제목·설명·썸네일을 가져와 링크에 저장한다 (LINK-14).
 *
 * <ul>
 *   <li>페이지 가져오기는 트랜잭션 밖에서 하고, 결과 저장만 {@link LinkService}의 짧은 트랜잭션으로 한다</li>
 *   <li>실패해도 예외를 밖으로 던지지 않고 링크를 FAILED로 남긴다. 사유는 로그에만 남기고 링크는 지우지 않는다</li>
 *   <li>제목을 실제로 바꿀지는 링크가 정한다 (사용자가 넣은 제목은 그대로)</li>
 *   <li>가져오는 사이 링크가 삭제되었거나 URL이 바뀌었으면 결과를 버린다. 바뀐 URL은 새 이벤트로 다시 가져온다</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LinkPreviewService {

	private final LinkService linkService;
	private final PageFetcher pageFetcher;

	/**
	 * 링크 하나의 제목·설명·썸네일을 가져온다. 링크 저장·URL 변경 트랜잭션이 커밋된 뒤 {@link LinkPreviewListener}가 별도 스레드에서 부른다.
	 *
	 * @param linkId 링크 ID
	 */
	public void loadPreview(Long linkId) {
		Optional<String> url = linkService.findUrlForPreview(linkId);
		if (url.isEmpty()) {
			log.info("미리보기를 가져올 링크가 없습니다 (삭제됨): linkId={}", linkId);
			return;
		}
		try {
			fetchPreview(linkId, url.get());
		} catch (RuntimeException exception) {
			log.error("링크 미리보기를 가져오는 중 예상하지 못한 오류: linkId={}", linkId, exception);
			linkService.failPreview(linkId, url.get());
		}
	}

	private void fetchPreview(Long linkId, String url) {
		PageFetchResult page = pageFetcher.fetch(url);
		if (!page.isSuccess()) {
			log.info("링크 미리보기 실패: linkId={}, reason={}", linkId, page.failure().getDescription());
			linkService.failPreview(linkId, url);
			return;
		}
		linkService.completePreview(linkId, url, page);
	}
}
