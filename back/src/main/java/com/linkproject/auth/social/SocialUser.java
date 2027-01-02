package com.linkproject.auth.social;

import com.linkproject.member.entity.SocialProvider;

/**
 * 소셜 서비스가 알려 준 사용자 정보.
 *
 * @param id 소셜 서비스의 회원 번호
 * @param email 인증된 이메일. 받지 못했거나 인증되지 않은 이메일이면 null이다
 * @param nickname 정리하지 않은 소셜 닉네임. 받지 못했으면 null이다
 */
public record SocialUser(SocialProvider provider, String id, String email, String nickname) {
}
