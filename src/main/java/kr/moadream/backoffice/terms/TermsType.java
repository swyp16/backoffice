package kr.moadream.backoffice.terms;

public enum TermsType {
    TERMS_OF_SERVICE("이용약관", true),
    PRIVACY_CONSENT("개인정보 수집·이용 동의", true),
    PRIVACY_POLICY("개인정보처리방침", false);

    private final String label;
    /** 지금 버전이 없으면 가입이 되지 않는 약관이다. */
    private final boolean required;

    TermsType(String label, boolean required) {
        this.label = label;
        this.required = required;
    }

    public String getLabel() {
        return label;
    }

    public boolean isRequired() {
        return required;
    }
}
