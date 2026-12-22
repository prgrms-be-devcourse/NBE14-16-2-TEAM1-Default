package com.linkproject.auth.scheduler;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.linkproject.auth.service.RefreshTokenService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 만료된 Refresh Token을 매일 지운다. 만료된 토큰은 폐기됐더라도 재사용 감지에 쓰지 않으므로 남길 필요가 없다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class RefreshTokenCleanupScheduler {

	private final RefreshTokenService refreshTokenService;

	@Scheduled(cron = "${auth.refresh-token.cleanup-cron}", zone = "Asia/Seoul")
	public void deleteExpired() {
		log.info("만료된 Refresh Token {}개를 지웠습니다.", refreshTokenService.deleteExpired());
	}
}
