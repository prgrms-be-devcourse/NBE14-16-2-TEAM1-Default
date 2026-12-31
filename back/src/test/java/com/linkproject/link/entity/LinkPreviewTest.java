package com.linkproject.link.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.linkproject.collection.entity.Collection;
import com.linkproject.member.entity.Member;

/** 원문에서 가져온 값의 길이 제한 (LINK-14). */
class LinkPreviewTest {

	private Link link;

	@BeforeEach
	void setUp() {
		Member member = Member.create("me@test.com", "{bcrypt}hash", "채운");
		link = Link.create(member, Collection.createDefault(member), "https://spring.io", null, null);
	}

	@Test
	void 제목은_100자_설명은_300자까지만_저장한다() {
		link.completePreview("가".repeat(101), "나".repeat(301), null);

		assertThat(link.getTitle()).isEqualTo("가".repeat(100));
		assertThat(link.getDescription()).isEqualTo("나".repeat(300));
	}

	@Test
	void 이모지_가운데에서_잘리면_그_이모지는_뺀다() {
		link.completePreview("가".repeat(99) + "😀", "나".repeat(299) + "😀", null);

		assertThat(link.getTitle()).isEqualTo("가".repeat(99));
		assertThat(link.getDescription()).isEqualTo("나".repeat(299));
	}

	@Test
	void 썸네일_주소는_2048자까지만_저장하고_넘으면_버린다() {
		String maxUrl = "https://a.com/" + "a".repeat(2048 - 14);

		link.completePreview(null, null, maxUrl);
		assertThat(link.getThumbnailUrl()).isEqualTo(maxUrl);

		link.completePreview(null, null, maxUrl + "a");
		assertThat(link.getThumbnailUrl()).isNull();
		assertThat(link.getPreviewStatus()).isEqualTo(PreviewStatus.DONE);
	}

	@Test
	void 빈_설명은_null로_저장한다() {
		link.completePreview(" ", " ", " ");

		assertThat(link.getTitle()).isEqualTo("https://spring.io");
		assertThat(link.getDescription()).isNull();
		assertThat(link.getThumbnailUrl()).isNull();
	}
}
