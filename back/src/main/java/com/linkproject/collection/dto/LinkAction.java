package com.linkproject.collection.dto;

/** 서랍을 삭제할 때 안에 있는 링크를 처리하는 방법 (COL-05). */
public enum LinkAction {

	/** 링크를 휴지통으로 옮긴다. */
	DELETE,

	/** 링크를 미분류 서랍으로 옮긴다. */
	MOVE
}
