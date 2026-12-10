package kr.moadream.backoffice.member;

public enum Provider {
    GOOGLE("구글"),
    KAKAO("카카오"),
    NAVER("네이버");

    private final String label;

    Provider(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
