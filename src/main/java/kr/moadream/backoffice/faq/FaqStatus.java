package kr.moadream.backoffice.faq;

public enum FaqStatus {
    VISIBLE("노출"),
    HIDDEN("숨김");

    private final String label;

    FaqStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
