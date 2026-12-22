package com.linkproject.ai.enrich;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.linkproject.ai.entity.AiFeature;
import com.linkproject.ai.fetch.PageFetchResult;
import com.linkproject.ai.fetch.PageFetcher;
import com.linkproject.ai.service.AiChatService;
import com.linkproject.collection.service.CollectionService;
import com.linkproject.link.service.LinkService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 링크 자동 보강 (F-AI-01). 페이지를 읽고 LLM으로 제목·3줄 요약·추천 서랍을 받아 링크에 저장한다.
 *
 * <ul>
 *   <li>페이지 가져오기와 LLM 호출은 트랜잭션 밖에서 하고, 결과 저장만 {@link LinkService}의 짧은 트랜잭션으로 한다</li>
 *   <li>링크는 링크 도메인의 {@link LinkService}로만 읽고 쓴다 (다른 도메인의 Repository를 직접 쓰지 않는다)</li>
 *   <li>어떤 단계가 실패해도 예외를 밖으로 던지지 않고 링크를 FAILED와 사유로 남긴다. 링크 자체는 지우지 않는다</li>
 *   <li>제목 후보는 페이지 제목, 없으면 LLM 제목이다. 실제로 바꿀지는 링크가 정한다 (사용자가 넣은 제목은 그대로)</li>
 *   <li>서랍은 옮기지 않고 추천 이름만 저장한다 (D-03)</li>
 *   <li>보강하는 사이 링크가 삭제되었거나 URL이 바뀌었으면 결과를 버린다. 바뀐 URL은 새 이벤트로 다시 보강한다</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LinkEnrichService {

	static final String LLM_FAILED = "AI 응답을 받지 못했습니다.";
	static final String BAD_ANSWER = "AI 응답 형식이 올바르지 않습니다.";
	static final String UNEXPECTED = "자동 보강 중 오류가 발생했습니다.";

	private final LinkService linkService;
	private final CollectionService collectionService;
	private final PageFetcher pageFetcher;
	private final AiChatService aiChatService;
	private final EnrichPrompt enrichPrompt;

	/**
	 * 링크 하나를 보강한다. 링크 저장·URL 변경 트랜잭션이 커밋된 뒤 {@link LinkEnrichListener}가 별도 스레드에서 부른다.
	 *
	 * @param linkId   보강할 링크
	 * @param memberId 링크 주인. AI 사용량을 이 회원으로 기록한다
	 */
	public void enrich(Long linkId, Long memberId) {
		Optional<String> url = linkService.findUrlForEnrichment(linkId);
		if (url.isEmpty()) {
			log.info("보강할 링크가 없습니다 (삭제됨): linkId={}", linkId);
			return;
		}
		try {
			enrichUrl(linkId, memberId, url.get());
		} catch (RuntimeException exception) {
			log.error("링크 자동 보강 중 예상하지 못한 오류: linkId={}", linkId, exception);
			fail(linkId, url.get(), UNEXPECTED);
		}
	}

	private void enrichUrl(Long linkId, Long memberId, String url) {
		PageFetchResult page = pageFetcher.fetch(url);
		if (!page.isSuccess()) {
			fail(linkId, url, page.failure().getDescription());
			return;
		}

		List<String> collectionNames = collectionService.getMyCollectionNames(memberId);
		String content;
		try {
			content = aiChatService.chat(memberId, AiFeature.ENRICH,
				enrichPrompt.messages(url, page, collectionNames)).content();
		} catch (RuntimeException exception) {
			log.warn("자동 보강 LLM 호출 실패: linkId={}", linkId, exception);
			fail(linkId, url, LLM_FAILED);
			return;
		}

		Optional<EnrichAnswer> answer = enrichPrompt.parse(content);
		if (answer.isEmpty()) {
			log.warn("자동 보강 LLM 답변을 읽지 못했습니다: linkId={}", linkId);
			fail(linkId, url, BAD_ANSWER);
			return;
		}
		EnrichAnswer result = answer.get();
		linkService.completeEnrichment(linkId, url, firstNonBlank(page.title(), result.title()), result.summary(),
			result.collection());
	}

	private void fail(Long linkId, String url, String reason) {
		linkService.failEnrichment(linkId, url, reason);
	}

	private static String firstNonBlank(String first, String second) {
		return first != null && !first.isBlank() ? first : second;
	}
}
