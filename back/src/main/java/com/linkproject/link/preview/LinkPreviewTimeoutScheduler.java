package com.linkproject.link.preview;

import java.time.Duration;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.linkproject.link.service.LinkService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 10분 넘게 PENDING인 링크를 FAILED로 바꾼다. 서버가 재시작되면 대기열이 사라져 PENDING으로 남기 때문이다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class LinkPreviewTimeoutScheduler {

	static final Duration PENDING_LIMIT = Duration.ofMinutes(10);

	private final LinkService linkService;

	@Scheduled(cron = "${link.preview.timeout-cron}", zone = "Asia/Seoul")
	public void failStalePreviews() {
		int failed = linkService.failStalePreviews(PENDING_LIMIT);
		if (failed > 0) {
			log.info("10분 넘게 PENDING인 링크 {}개를 FAILED로 바꿨습니다.", failed);
		}
	}
}
