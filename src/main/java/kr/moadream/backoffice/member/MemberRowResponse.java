package kr.moadream.backoffice.member;

public record MemberRowResponse(String id, String name, String email, String provider, boolean withdrawn,
        String joinedAt) {
}
