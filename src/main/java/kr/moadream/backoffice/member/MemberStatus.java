package kr.moadream.backoffice.member;

public enum MemberStatus {
    ACTIVE("활동"),
    WITHDRAWN("탈퇴");

    private final String label;

    MemberStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
