package kr.moadream.backoffice.faq;

/**
 * 등록·수정 폼. 길이와 빈 값은 backend가 검사하고, 거절하면 입력값을 그대로 폼에 다시 보인다.
 */
public record FaqRequest(String question, String answer) {
}
