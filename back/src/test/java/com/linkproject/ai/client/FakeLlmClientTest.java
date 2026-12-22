package com.linkproject.ai.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.linkproject.ai.dto.LlmMessage;
import com.linkproject.ai.dto.LlmResponse;
import com.linkproject.ai.dto.LlmTool;
import com.linkproject.ai.dto.LlmToolCall;

class FakeLlmClientTest {

	private final LlmClient llmClient = new FakeLlmClient();

	@Test
	void 마지막_사용자_메시지를_고정_접두어와_함께_돌려준다() {
		LlmResponse response = llmClient.chat(List.of(
				LlmMessage.system("요약한다."),
				LlmMessage.user("첫 질문"),
				LlmMessage.assistant("첫 답변"),
				LlmMessage.user("JWT 글 찾아 줘")));

		assertThat(response.content()).isEqualTo("[Fake 응답] JWT 글 찾아 줘");
		assertThat(response.hasToolCalls()).isFalse();
	}

	@Test
	void 시스템_메시지에_JSON_예시가_있으면_그_예시로_답한다() {
		LlmResponse response = llmClient.chat(List.of(
				LlmMessage.system("아래 형식의 JSON 하나만 답한다.\n  {\"title\": \"제목\"}  \n- title: 제목"),
				LlmMessage.user("요약해 줘")));

		assertThat(response.content()).isEqualTo("{\"title\": \"제목\"}");
	}

	@Test
	void Tool을_넘겨도_호출하지_않는다() {
		LlmTool searchLinks = new LlmTool("searchLinks", "저장한 링크를 검색한다.", "{\"type\":\"object\"}");

		LlmResponse response = llmClient.chat(List.of(LlmMessage.user("검색해 줘")), List.of(searchLinks));

		assertThat(response.toolCalls()).isEmpty();
	}

	@Test
	void 토큰_사용량을_글자_수로_돌려준다() {
		LlmResponse response = llmClient.chat(List.of(LlmMessage.system("요약"), LlmMessage.user("본문")));

		assertThat(response.usage().promptTokens()).isEqualTo(4);
		assertThat(response.usage().completionTokens()).isEqualTo(response.content().length());
		assertThat(response.usage().totalTokens())
				.isEqualTo(response.usage().promptTokens() + response.usage().completionTokens());
	}

	@Test
	void 같은_입력이면_항상_같은_응답이다() {
		List<LlmMessage> messages = List.of(LlmMessage.user("같은 질문"));

		assertThat(llmClient.chat(messages)).isEqualTo(llmClient.chat(messages));
	}

	@Test
	void 사용자_메시지가_없으면_접두어만_돌려준다() {
		LlmResponse response = llmClient.chat(List.of(
				LlmMessage.system("요약"),
				LlmMessage.assistant(null, List.of(new LlmToolCall("call-1", "searchLinks", "{}"))),
				LlmMessage.tool("call-1", "[]")));

		assertThat(response.content()).isEqualTo(FakeLlmClient.RESPONSE_PREFIX);
	}

	@Test
	void 메시지가_비어_있으면_예외다() {
		assertThatThrownBy(() -> llmClient.chat(List.of()))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
