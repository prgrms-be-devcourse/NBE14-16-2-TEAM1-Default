package com.linkproject.auth.social;

import java.text.Normalizer;
import java.util.concurrent.ThreadLocalRandom;

import com.linkproject.member.entity.Member;

/** 소셜 닉네임을 서비스의 닉네임 규칙(한글·영문·숫자 2~10자)에 맞춘다. */
final class SocialNickname {

	private static final int MIN_LENGTH = 2;

	private SocialNickname() {
	}

	/** 허용하지 않는 문자를 빼고 10자까지만 쓴다. 2자보다 짧거나 없으면 "회원4821"처럼 만든다. */
	static String from(String socialNickname) {
		// 자음과 모음이 나뉘어 온 한글(NFD)을 합치지 않으면 모두 지워진다
		String nickname = socialNickname == null ? ""
			: Normalizer.normalize(socialNickname, Normalizer.Form.NFC).replaceAll("[^가-힣A-Za-z0-9]", "");
		if (nickname.length() < MIN_LENGTH) {
			return "회원" + ThreadLocalRandom.current().nextInt(1000, 10000);
		}
		return nickname.substring(0, Math.min(nickname.length(), Member.NICKNAME_MAX_LENGTH));
	}
}
