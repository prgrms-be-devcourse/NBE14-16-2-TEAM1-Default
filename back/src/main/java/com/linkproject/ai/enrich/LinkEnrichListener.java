package com.linkproject.ai.enrich;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.linkproject.link.event.LinkEnrichRequestedEvent;

import lombok.extern.slf4j.Slf4j;

/**
 * 링크 보강 요청 이벤트(새 링크 저장·URL 변경)를 받아 자동 보강을 비동기로 시작한다 (F-AI-01).
 *
 * <ul>
 *   <li>링크 저장·수정 트랜잭션이 커밋된 뒤에만 실행한다. 롤백되면 보강하지 않는다</li>
 *   <li>보강 전용 스레드 {@value #THREADS}개에서 돌린다. 앱 전체 {@code @EnableAsync}·기본 실행기를 바꾸지 않으려고
 *   이 클래스 안에 실행기를 둔다</li>
 *   <li>대기열({@value #QUEUE_CAPACITY}개)이 가득 차면 그 링크는 PENDING으로 남기고 로그만 남긴다.
 *   링크 저장 응답은 막지 않으며, 정보 새로고침(#40)으로 다시 보강할 수 있다</li>
 * </ul>
 */
@Slf4j
@Component
public class LinkEnrichListener implements DisposableBean {

	static final int THREADS = 4;
	static final int QUEUE_CAPACITY = 500;
	private static final long SHUTDOWN_WAIT_SECONDS = 10;

	private final LinkEnrichService linkEnrichService;
	private final ThreadPoolExecutor executor;

	public LinkEnrichListener(LinkEnrichService linkEnrichService) {
		this.linkEnrichService = linkEnrichService;
		AtomicInteger threadNumber = new AtomicInteger();
		this.executor = new ThreadPoolExecutor(THREADS, THREADS, 0L, TimeUnit.MILLISECONDS,
			new ArrayBlockingQueue<>(QUEUE_CAPACITY),
			runnable -> new Thread(runnable, "enrich-" + threadNumber.incrementAndGet()),
			(runnable, pool) -> log.warn("자동 보강 대기열이 가득 차서 건너뜁니다 (PENDING으로 남음)"));
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onEnrichRequested(LinkEnrichRequestedEvent event) {
		executor.execute(() -> linkEnrichService.enrich(event.linkId(), event.memberId()));
	}

	/** 앱 종료 시 진행 중인 보강을 잠깐 기다린다. 끝나지 않은 링크는 PENDING으로 남는다. */
	@Override
	public void destroy() throws InterruptedException {
		executor.shutdown();
		if (!executor.awaitTermination(SHUTDOWN_WAIT_SECONDS, TimeUnit.SECONDS)) {
			executor.shutdownNow();
		}
	}
}
