package kr.moadream.backoffice.member;

public record MemberDetailResponse(String id, String name, String email, String provider, boolean withdrawn,
        String joinedAt, String termsAgreedAt, String withdrawnAt) {
}
