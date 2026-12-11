package kr.moadream.backoffice.terms;

public record TermsDetailResponse(String id, TermsType type, int version, String content, String effectiveDate,
        String createdAt, boolean active) {
}
