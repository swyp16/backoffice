package kr.moadream.backoffice.faq;

public record FaqRowResponse(String id, String question, String answer, boolean visible, String updatedAt) {
}
