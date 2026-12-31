package com.linkproject.link.preview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkUpdateRequest;
import com.linkproject.link.entity.Link;
import com.linkproject.link.entity.PreviewStatus;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.link.service.LinkService;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

/**
 * 제목·설명·썸네일 가져오기: 성공·페이지 실패 흐름, 실패해도 링크는 남는다, 사용자가 넣은 제목은 덮어쓰지 않는다,
 * URL을 바꾸면 다시 가져오고 옛 URL의 결과는 버린다.
 * 페이지는 가짜로 바꾼다. 커밋된 데이터로 동작하므로 테스트 트랜잭션 없이 돌리고 끝나면 지운다.
 */
@SpringBootTest
class LinkPreviewServiceTest {

	private static final String URL = "https://spring.io/blog";
	private static final String NEW_URL = "https://kotlinlang.org/docs";
	private static final String DESCRIPTION = "스프링 소식";
	private static final String THUMBNAIL_URL = "https://spring.io/og.png";
	/** 비동기 작업을 기다리는 최대 시간. CI가 느려도 넉넉하게 잡는다. */
	private static final long ASYNC_WAIT_MILLIS = 10_000;

	@MockitoBean
	private PageFetcher pageFetcher;

	@MockitoSpyBean
	private LinkPreviewListener linkPreviewListener;

	@Autowired
	private LinkPreviewService linkPreviewService;

	@Autowired
	private LinkService linkService;

	@Autowired
	private LinkRepository linkRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private TransactionTemplate transactionTemplate;

	private Member me;
	private Collection defaultCollection;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "채운"));
		defaultCollection = collectionRepository.save(Collection.createDefault(me));
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.success("Spring Blog", DESCRIPTION, THUMBNAIL_URL));
	}

	@AfterEach
	void tearDown() {
		linkRepository.deleteAllInBatch();
		collectionRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	@Test
	void 비워_둔_제목과_설명_썸네일이_채워지고_DONE이다() {
		Long linkId = saveLink(null);
		LocalDateTime updatedAt = linkRepository.findById(linkId).orElseThrow().getUpdatedAt();

		linkPreviewService.loadPreview(linkId);

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getPreviewStatus()).isEqualTo(PreviewStatus.DONE);
		assertThat(link.getTitle()).isEqualTo("Spring Blog");
		assertThat(link.getDescription()).isEqualTo(DESCRIPTION);
		assertThat(link.getThumbnailUrl()).isEqualTo(THUMBNAIL_URL);
		assertThat(link.getUpdatedAt()).as("자동으로 채워도 수정일은 그대로다").isEqualTo(updatedAt);
	}

	@Test
	void 사용자가_넣은_제목은_덮어쓰지_않는다() {
		Long linkId = saveLink("내가 붙인 제목");

		linkPreviewService.loadPreview(linkId);

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getPreviewStatus()).isEqualTo(PreviewStatus.DONE);
		assertThat(link.getTitle()).isEqualTo("내가 붙인 제목");
		assertThat(link.getDescription()).isEqualTo(DESCRIPTION);
	}

	@Test
	void 페이지에_아무_값이_없어도_URL_제목을_그대로_두고_DONE이다() {
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.success(null, null, null));
		Long linkId = saveLink(null);

		linkPreviewService.loadPreview(linkId);

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getPreviewStatus()).isEqualTo(PreviewStatus.DONE);
		assertThat(link.getTitle()).isEqualTo(URL);
	}

	@Test
	void 페이지를_못_가져오면_FAILED이고_제목은_URL_그대로다() {
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.failure(PageFetchFailure.TIMEOUT));
		Long linkId = saveLink(null);

		linkPreviewService.loadPreview(linkId);

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getPreviewStatus()).isEqualTo(PreviewStatus.FAILED);
		assertThat(link.getTitle()).isEqualTo(URL);
	}

	@Test
	void 실패한_뒤_다시_성공하면_DONE이다() {
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.failure(PageFetchFailure.HTTP_ERROR));
		Long linkId = saveLink(null);
		linkPreviewService.loadPreview(linkId);
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.success("Spring Blog", DESCRIPTION, THUMBNAIL_URL));

		linkPreviewService.loadPreview(linkId);

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getPreviewStatus()).isEqualTo(PreviewStatus.DONE);
	}

	@Test
	void 삭제된_링크는_아무것도_하지_않는다() {
		linkPreviewService.loadPreview(Long.MAX_VALUE);

		verify(pageFetcher, never()).fetch(anyString());
	}

	@Test
	void 링크를_저장하면_커밋_뒤_비동기로_가져온다() {
		Long linkId = linkService.create(me.getId(), new LinkCreateRequest(URL, null, null, null, null)).linkId();

		Link link = awaitLink(linkId, found -> found.getPreviewStatus() != PreviewStatus.PENDING);
		assertThat(link.getPreviewStatus()).isEqualTo(PreviewStatus.DONE);
		assertThat(link.getTitle()).isEqualTo("Spring Blog");
	}

	@Test
	void 링크_저장이_롤백되면_가져오지_않는다() {
		transactionTemplate.executeWithoutResult(status -> {
			linkService.create(me.getId(), new LinkCreateRequest(URL, null, null, null, null));
			status.setRollbackOnly();
		});

		verify(linkPreviewListener, never()).onPreviewRequested(any());
		assertThat(linkRepository.count()).isZero();
	}

	@Test
	void 가져오기에_실패해도_저장한_링크는_남는다() {
		when(pageFetcher.fetch(anyString())).thenReturn(PageFetchResult.failure(PageFetchFailure.UNKNOWN_HOST));

		Long linkId = linkService.create(me.getId(), new LinkCreateRequest(URL, "제목", "메모", null, null)).linkId();

		Link link = awaitLink(linkId, found -> found.getPreviewStatus() != PreviewStatus.PENDING);
		assertThat(link.getPreviewStatus()).isEqualTo(PreviewStatus.FAILED);
		assertThat(link.getTitle()).isEqualTo("제목");
		assertThat(link.getMemo()).isEqualTo("메모");
	}

	@Test
	void 가져오는_사이_URL이_바뀌면_옛_URL의_결과는_버린다() {
		Long linkId = saveLink(null);
		when(pageFetcher.fetch(URL)).thenAnswer(invocation -> {
			transactionTemplate.executeWithoutResult(status -> linkRepository.findById(linkId).orElseThrow()
				.changeUrl(NEW_URL));
			return PageFetchResult.success("Spring Blog", DESCRIPTION, THUMBNAIL_URL);
		});

		linkPreviewService.loadPreview(linkId);

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getUrl()).isEqualTo(NEW_URL);
		assertThat(link.getPreviewStatus()).isEqualTo(PreviewStatus.PENDING);
		assertThat(link.getTitle()).as("옛 페이지 제목을 쓰지 않는다").isEqualTo(NEW_URL);
		assertThat(link.getDescription()).isNull();
		assertThat(link.getThumbnailUrl()).isNull();
	}

	@Test
	void URL을_바꾸는_중에_옛_URL의_결과가_저장돼도_새_URL에_남지_않는다() {
		doNothing().when(linkPreviewListener).onPreviewRequested(any());
		Long linkId = saveLink(null);
		TransactionTemplate previewTransaction = new TransactionTemplate(transactionTemplate.getTransactionManager());
		previewTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		// 사용자 요청이 링크를 읽은 뒤, 저장하기 전에 옛 URL의 결과가 먼저 저장되는 상황
		transactionTemplate.executeWithoutResult(status -> {
			Link link = linkRepository.findById(linkId).orElseThrow();
			previewTransaction.executeWithoutResult(inner -> linkPreviewService.loadPreview(linkId));
			assertThat(link.getPreviewStatus()).isEqualTo(PreviewStatus.PENDING);
			linkService.update(me.getId(), linkId, new LinkUpdateRequest(NEW_URL, null, null, null, null));
		});

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getUrl()).isEqualTo(NEW_URL);
		assertThat(link.getPreviewStatus()).isEqualTo(PreviewStatus.PENDING);
		assertThat(link.getTitle()).isEqualTo(NEW_URL);
		assertThat(link.getDescription()).isNull();
		assertThat(link.getThumbnailUrl()).isNull();
	}

	@Test
	void URL을_바꾸는_트랜잭션이_끝나기_전에_결과를_저장하려_하면_기다렸다가_버린다() throws Exception {
		Long linkId = saveLink(null);

		CompletableFuture<Void> saving = transactionTemplate.execute(status -> {
			linkRepository.findById(linkId).orElseThrow().changeUrl(NEW_URL);
			linkRepository.flush();
			CompletableFuture<Void> started = CompletableFuture.runAsync(() -> linkService.completePreview(linkId, URL,
				PageFetchResult.success("Spring Blog", DESCRIPTION, THUMBNAIL_URL)));
			sleep(300);
			assertThat(started).as("링크가 잠겨 있어 기다린다").isNotDone();
			return started;
		});
		saving.get(ASYNC_WAIT_MILLIS, TimeUnit.MILLISECONDS);

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getPreviewStatus()).isEqualTo(PreviewStatus.PENDING);
		assertThat(link.getTitle()).isEqualTo(NEW_URL);
		assertThat(link.getDescription()).isNull();
	}

	@Test
	void 가져오는_사이_휴지통으로_옮겨도_결과를_저장한다() {
		Long linkId = saveLink(null);
		transactionTemplate.executeWithoutResult(status -> linkRepository.findById(linkId).orElseThrow()
			.moveToTrash(LocalDateTime.now()));

		linkPreviewService.loadPreview(linkId);

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getDeletedAt()).isNotNull();
		assertThat(link.getDescription()).isEqualTo(DESCRIPTION);
	}

	@Test
	void 사용자가_수정하는_사이_가져오기가_끝나도_결과가_남는다() {
		Long linkId = saveLink(null);
		TransactionTemplate previewTransaction = new TransactionTemplate(transactionTemplate.getTransactionManager());
		previewTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

		// 사용자 요청이 링크를 읽은 뒤, 저장하기 전에 가져온 결과가 먼저 저장되는 상황
		transactionTemplate.executeWithoutResult(status -> {
			Link link = linkRepository.findById(linkId).orElseThrow();
			previewTransaction.executeWithoutResult(inner -> linkPreviewService.loadPreview(linkId));
			link.changeMemo("메모");
		});

		Link link = linkRepository.findById(linkId).orElseThrow();
		assertThat(link.getMemo()).isEqualTo("메모");
		assertThat(link.getPreviewStatus()).isEqualTo(PreviewStatus.DONE);
		assertThat(link.getTitle()).isEqualTo("Spring Blog");
	}

	@Test
	void URL을_바꾸면_커밋_뒤_새_URL로_다시_가져온다() {
		when(pageFetcher.fetch(URL)).thenReturn(PageFetchResult.success(null, null, null));
		Long linkId = linkService.create(me.getId(), new LinkCreateRequest(URL, null, null, null, null)).linkId();
		awaitLink(linkId, found -> found.getPreviewStatus() == PreviewStatus.DONE);
		when(pageFetcher.fetch(NEW_URL)).thenReturn(PageFetchResult.success("Kotlin Docs", "코틀린 문서", null));

		linkService.update(me.getId(), linkId, new LinkUpdateRequest(NEW_URL, null, null, null, null));

		verify(pageFetcher, timeout(ASYNC_WAIT_MILLIS)).fetch(NEW_URL);
		Link link = awaitLink(linkId, found -> found.getPreviewStatus() == PreviewStatus.DONE);
		assertThat(link.getUrl()).isEqualTo(NEW_URL);
		assertThat(link.getTitle()).isEqualTo("Kotlin Docs");
	}

	@Test
	void URL이_그대로면_다시_가져오지_않는다() {
		Long linkId = linkService.create(me.getId(), new LinkCreateRequest(URL, null, null, null, null)).linkId();

		linkService.update(me.getId(), linkId, new LinkUpdateRequest(URL, "새 제목", null, null, null));

		verify(linkPreviewListener, times(1)).onPreviewRequested(any());
		awaitLink(linkId, found -> found.getPreviewStatus() != PreviewStatus.PENDING);
	}

	private Long saveLink(String title) {
		return linkRepository.save(Link.create(me, defaultCollection, URL, title, null)).getId();
	}

	/** 비동기 작업이 끝날 때까지 기다린다. */
	private Link awaitLink(Long linkId, Predicate<Link> done) {
		long deadline = System.currentTimeMillis() + ASYNC_WAIT_MILLIS;
		Link link = linkRepository.findById(linkId).orElseThrow();
		while (!done.test(link) && System.currentTimeMillis() < deadline) {
			sleep(50);
			link = linkRepository.findById(linkId).orElseThrow();
		}
		return link;
	}

	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException exception) {
			throw new IllegalStateException(exception);
		}
	}
}
