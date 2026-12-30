package com.linkproject.global.mail;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.thymeleaf.autoconfigure.ThymeleafAutoConfiguration;

class EmailTemplateRendererTest {

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(ThymeleafAutoConfiguration.class))
		.withBean(EmailTemplateRenderer.class);

	@Test
	void 공통_틀에_본문_조각과_안내를_넣고_값의_태그는_글자로_바꾼다() {
		contextRunner.run(context -> {
			String html = context.getBean(EmailTemplateRenderer.class).render("sample", Map.of(
				"title", "<script>제목</script>",
				"code", "K7M2QX",
				"url", "https://example.com/links?page=1&size=20"));

			assertThat(html).startsWith("<!DOCTYPE html>")
				.containsSubsequence("LinkDrawer</td>", "&lt;script&gt;제목&lt;/script&gt;</p>", "K7M2QX</td>",
					"설명 문구</p>", "href=\"https://example.com/links?page=1&amp;size=20\"", "버튼 문구</a>",
					"맨 아래 안내</td>")
				.doesNotContain("<script>", " th:");
		});
	}
}
