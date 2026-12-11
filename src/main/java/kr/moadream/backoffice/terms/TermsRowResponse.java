package kr.moadream.backoffice.terms;

public record TermsRowResponse(String id, int version, String effectiveDate, String createdAt, boolean active) {
}
