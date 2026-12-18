package com.linkproject.ai.client;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** 설정값 ai.llm.provider로 LlmClient 구현을 고르는지, 기본 설정에서 API 키 없이 서버가 뜨는지 확인한다. */
@SpringBootTest
class LlmClientSelectionTest {

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
			.withUserConfiguration(FakeLlmClient.class);

	@Autowired
	private LlmClient llmClient;

	@Test
	void 기본_설정이면_서버가_Fake로_뜬다() {
		assertThat(llmClient).isInstanceOf(FakeLlmClient.class);
	}

	@Test
	void 설정값이_없어도_Fake를_쓴다() {
		contextRunner.run(context -> assertThat(context).hasSingleBean(FakeLlmClient.class));
	}

	@Test
	void 다른_구현을_고르면_Fake는_빠진다() {
		contextRunner.withPropertyValues("ai.llm.provider=openai")
				.run(context -> assertThat(context).doesNotHaveBean(FakeLlmClient.class));
	}
}
