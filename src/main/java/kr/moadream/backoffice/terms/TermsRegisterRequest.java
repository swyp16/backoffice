package kr.moadream.backoffice.terms;

/**
 * 새 버전 등록 폼. 원문은 줄바꿈(CRLF)만 LF로 맞춰 backend에 보내고, 검증은 backend가 한다.
 */
public record TermsRegisterRequest(TermsType type, String content, String effectiveDate, Boolean confirm) {

    public TermsRegisterRequest {
        content = content == null ? "" : content;
        effectiveDate = effectiveDate == null ? "" : effectiveDate;
        confirm = Boolean.TRUE.equals(confirm);
    }
}
