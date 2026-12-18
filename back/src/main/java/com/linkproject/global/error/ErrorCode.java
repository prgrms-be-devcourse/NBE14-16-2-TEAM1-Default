package com.linkproject.global.error;

import org.springframework.http.HttpStatus;

/**
 * 모든 도메인 에러 코드 enum이 구현하는 공통 인터페이스.
 *
 * <p>code = HTTP 상태(3자리) + 도메인 번호(2자리). 예: 링크 없음 = 404 + 30 = 40430.
 * 도메인마다 번호대가 정해져 있고, 각 담당자가 자기 패키지에 enum을 만든다.
 *
 * <table>
 *   <tr><th>번호대</th><th>도메인</th><th>enum</th></tr>
 *   <tr><td>00~09</td><td>공통 (인증 필터 401·403 포함)</td><td>CommonErrorCode</td></tr>
 *   <tr><td>10~14</td><td>회원</td><td>MemberErrorCode</td></tr>
 *   <tr><td>15~19</td><td>인증</td><td>AuthErrorCode</td></tr>
 *   <tr><td>20~29</td><td>저장소</td><td>CollectionErrorCode</td></tr>
 *   <tr><td>30~39</td><td>링크</td><td>LinkErrorCode</td></tr>
 *   <tr><td>40~49</td><td>리마인드 (읽음·마감일·알림·브리핑)</td><td>ReminderErrorCode</td></tr>
 *   <tr><td>50~59</td><td>AI (보강·LLM)</td><td>AiErrorCode</td></tr>
 *   <tr><td>60~69</td><td>에이전트 (대화·제안)</td><td>AgentErrorCode</td></tr>
 *   <tr><td>70~79</td><td>할 일</td><td>TodoErrorCode</td></tr>
 *   <tr><td>90~99</td><td>관리자</td><td>AdminErrorCode</td></tr>
 * </table>
 *
 * <pre>{@code
 * public enum LinkErrorCode implements ErrorCode {
 *     LINK_NOT_FOUND(HttpStatus.NOT_FOUND, 40430, "링크를 찾을 수 없습니다.");
 *     ...
 * }
 * }</pre>
 */
public interface ErrorCode {

	HttpStatus getHttpStatus();

	int getCode();

	String getMessage();
}
