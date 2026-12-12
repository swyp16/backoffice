package kr.moadream.backoffice.inquiry;

public record InquiryListRequest(InquiryStatus status, InquiryCategory category, Integer page, String id) {

    public InquiryListRequest {
        page = page == null ? 1 : page;
        id = id == null || id.isEmpty() ? null : id;
    }
}
