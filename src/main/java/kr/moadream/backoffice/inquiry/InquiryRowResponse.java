package kr.moadream.backoffice.inquiry;

public record InquiryRowResponse(String id, String number, InquiryCategory category, String title,
        String requesterName, String createdAt, InquiryStatus status) {
}
