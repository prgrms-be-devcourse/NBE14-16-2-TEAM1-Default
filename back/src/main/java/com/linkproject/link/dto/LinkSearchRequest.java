package com.linkproject.link.dto;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;

import io.swagger.v3.oas.annotations.media.Schema;

public record LinkSearchRequest(
	@Schema(description = "제목, URL, 메모, 태그 이름에서 찾을 말. 띄어 쓴 단어가 모두 있는 링크를 찾는다. "
		+ "앞의 10단어까지만 쓴다. 대소문자와 띄어쓰기 차이는 무시한다. 비우면 나머지 조건으로만 찾는다", example = "스프링 인증")
	String keyword,

	@Schema(description = "찾을 서랍. 비우면 내 전체 서랍", example = "1")
	Long collectionId,

	@Schema(description = "true: 읽은 것만, false: 안 읽은 것만, 비우면 전체", example = "false")
	Boolean read,

	@Schema(description = "이 날짜부터 저장한 링크만. 고른 날짜도 포함한다 (한국 시간)", example = "2026-12-01")
	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	LocalDate savedFrom
) {

	private static final int MAX_WORDS = 10;
	private static final String SPACES = "[\\s\\p{Z}]+";

	public List<String> words() {
		return keyword == null
			? List.of()
			: Arrays.stream(keyword.split(SPACES))
				.filter(word -> !word.isEmpty())
				.distinct()
				.limit(MAX_WORDS)
				.toList();
	}
}
