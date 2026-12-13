package kr.moadream.backoffice.funding;

public enum FundingType {
    MY_WISH("내 위시"),
    SURPRISE("친구 몰래");

    private final String label;

    FundingType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
