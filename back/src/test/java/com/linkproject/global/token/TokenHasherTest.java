package com.linkproject.global.token;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TokenHasherTest {

	private static final String SECRET = "0123456789abcdef0123456789abcdef";

	private final TokenHasher hasher = hasher(SECRET);

	private static TokenHasher hasher(String secret) {
		return new TokenHasher(SecretKeys.resolve("TOKEN_SECRET", secret, false));
	}

	/** 기대값은 node의 crypto로 따로 계산했다. */
	@Test
	void HMAC_SHA256의_16진수_64자를_만든다() {
		assertThat(hasher.hash("refresh-token")).isEqualTo("fff695e6d5a9e07bdc786a1c4deeb3a724d7edcd844d4295b5066fce46db4c44");
	}

	/** 64바이트 이상인 비밀키는 HmacSHA512 키로 만들어지지만 해시는 항상 HMAC-SHA256이어야 한다. */
	@Test
	void 비밀키가_길어도_HMAC_SHA256이다() {
		assertThat(hasher(SECRET.repeat(2)).hash("refresh-token")).isEqualTo("fe3a7b15e28dc651ef760b36b8e4613b5399ee247c5bb05038fe0a05b87c8a56");
	}

	@Test
	void 같은_값은_해시가_같고_값이나_비밀키가_다르면_다르다() {
		String hash = hasher.hash("123456");

		assertThat(hasher.hash("123456")).isEqualTo(hash);
		assertThat(hasher.hash("123457")).isNotEqualTo(hash);
		assertThat(hasher("another-secret-0123456789abcdef-").hash("123456")).isNotEqualTo(hash);
	}
}
