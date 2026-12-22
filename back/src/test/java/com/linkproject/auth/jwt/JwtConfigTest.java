package com.linkproject.auth.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class JwtConfigTest {

	private static final String SECRET = "0123456789abcdef0123456789abcdef";

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withUserConfiguration(JwtConfig.class);

	@Test
	void local에서_키가_없으면_켤_때마다_다른_키를_만든다() {
		assertThat(JwtConfig.resolveKey("", true)).isNotEqualTo(JwtConfig.resolveKey("", true));
		contextRunner.withPropertyValues("spring.profiles.active=local")
			.run(context -> assertThat(context).hasSingleBean(JwtTokenProvider.class));
	}

	@Test
	void local이_아닌데_키가_없으면_서버가_뜨지_않는다() {
		contextRunner.withPropertyValues("spring.profiles.active=prod", "jwt.secret=")
			.run(context -> assertThat(context).hasFailed());
	}

	@Test
	void 키가_있으면_그_키를_쓴다() {
		assertThat(JwtConfig.resolveKey(SECRET, false).getEncoded()).isEqualTo(SECRET.getBytes());
	}

	@Test
	void 키가_32바이트보다_짧으면_거부하고_키를_메시지에_남기지_않는다() {
		assertThatThrownBy(() -> JwtConfig.resolveKey("short-secret", false))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("32바이트")
			.hasMessageNotContaining("short-secret");
	}
}
