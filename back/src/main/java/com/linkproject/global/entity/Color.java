package com.linkproject.global.entity;

import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * 서랍과 태그가 함께 쓰는 색상 8가지 (COL-07, TAG-01). 고르지 않으면 {@link #GRAY}.
 */
@JsonDeserialize(using = ColorDeserializer.class)
public enum Color {
	/** 회색 (기본) */
	GRAY,
	/** 빨강 */
	RED,
	/** 주황 */
	ORANGE,
	/** 노랑 */
	YELLOW,
	/** 초록 */
	GREEN,
	/** 파랑 */
	BLUE,
	/** 보라 */
	PURPLE,
	/** 분홍 */
	PINK
}
