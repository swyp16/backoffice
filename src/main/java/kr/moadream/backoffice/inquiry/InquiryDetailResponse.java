package kr.moadream.backoffice.inquiry;

public record InquiryDetailResponse(InquiryRowResponse summary, String requesterId, String content, String answer,
        String answeredAt) {

    public boolean canAnswer() {
        return summary.status() == InquiryStatus.WAITING;
    }
}
