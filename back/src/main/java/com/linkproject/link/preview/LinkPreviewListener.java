package com.linkproject.link.preview;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.linkproject.link.event.LinkPreviewRequestedEvent;

import lombok.extern.slf4j.Slf4j;

/**
 * 새 링크 저장·URL 변경 이벤트를 받아 제목·설명·썸네일을 비동기로 가져온다.
 *
 * <ul>
 *   <li>링크 저장·수정 트랜잭션이 커밋된 뒤에만 실행한다. 롤백되면 가져오지 않는다</li>
 *   <li>전용 스레드 {@value #THREADS}개에서 돌린다. 앱 전체 {@code @EnableAsync}·기본 실행기를 바꾸지 않으려고
 *   이 클래스 안에 실행기를 둔다</li>
 *   <li>대기열({@value #QUEUE_CAPACITY}개)이 가득 차면 그 링크는 건너뛰고 로그만 남긴다. 링크 저장 응답은 막지 않는다.
 *   PENDING으로 남은 링크는 {@link LinkPreviewTimeoutScheduler}가 FAILED로 바꾼다</li>
 * </ul>
 */
@Slf4j
@Component
public class LinkPreviewListener implements DisposableBean {

	static final int THREADS = 4;
	static final int QUEUE_CAPACITY = 500;
	private static final long SHUTDOWN_WAIT_SECONDS = 10;

	private final LinkPreviewService linkPreviewService;
	private final ThreadPoolExecutor executor;

	public LinkPreviewListener(LinkPreviewService linkPreviewService) {
		this.linkPreviewService = linkPreviewService;
		AtomicInteger threadNumber = new AtomicInteger();
		this.executor = new ThreadPoolExecutor(THREADS, THREADS, 0L, TimeUnit.MILLISECONDS,
			new ArrayBlockingQueue<>(QUEUE_CAPACITY),
			runnable -> new Thread(runnable, "preview-" + threadNumber.incrementAndGet()),
			(runnable, pool) -> log.warn("링크 미리보기 대기열이 가득 차서 건너뜁니다 (PENDING으로 남음)"));
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onPreviewRequested(LinkPreviewRequestedEvent event) {
		executor.execute(() -> linkPreviewService.loadPreview(event.linkId()));
	}

	/** 앱 종료 시 진행 중인 작업을 잠깐 기다린다. 끝나지 않은 링크는 PENDING으로 남는다. */
	@Override
	public void destroy() throws InterruptedException {
		executor.shutdown();
		if (!executor.awaitTermination(SHUTDOWN_WAIT_SECONDS, TimeUnit.SECONDS)) {
			executor.shutdownNow();
		}
	}
}
