package kr.moadream.backoffice.inquiry;

public enum InquiryCategory {
    FUNDING("펀딩 열기·참여"), TRANSFER("송금 및 입금 확인"), ACCOUNT("계정 및 로그인"),
    SERVICE_ERROR("서비스 오류"), OTHER("기타");

    private final String label;

    InquiryCategory(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
