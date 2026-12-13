package kr.moadream.backoffice.funding;

/** backend 펀딩 상태. 끝난 상태는 흐리게 보인다. */
public enum FundingStatus {
    IN_PROGRESS("진행 중", "is-soft"),
    PARTICIPATION_CLOSED("참여 마감", "is-outline"),
    ACHIEVED("목표 달성", "is-muted"),
    FAILED("미달성", "is-muted"),
    CANCELED("취소", "is-muted");

    private final String label;
    private final String badge;

    FundingStatus(String label, String badge) {
        this.label = label;
        this.badge = badge;
    }

    public String getLabel() {
        return label;
    }

    /** 배지에 붙이는 상태 클래스. */
    public String getBadge() {
        return badge;
    }
}
