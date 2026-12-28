package com.linkproject.global.token;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class TokenConfigTest {

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withUserConfiguration(TokenConfig.class);

	@Test
	void local에서는_비밀키가_없어도_서버가_뜬다() {
		contextRunner.withPropertyValues("spring.profiles.active=local")
			.run(context -> assertThat(context).hasSingleBean(TokenHasher.class)
				.hasSingleBean(SignedTokenProvider.class));
	}

	@Test
	void local이_아닌데_비밀키가_없거나_짧으면_서버가_뜨지_않는다() {
		contextRunner.withPropertyValues("spring.profiles.active=prod", "token.secret=")
			.run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining("TOKEN_SECRET"));
		contextRunner.withPropertyValues("spring.profiles.active=prod", "token.secret=short-secret")
			.run(context -> assertThat(context).getFailure().rootCause()
				.hasMessageContaining("32바이트")
				.hasMessageNotContaining("short-secret"));
	}
}
