package kr.moadream.backoffice.member;

import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 목록 화면의 검색 조건. page는 1부터 센다.
 */
public record MemberSearchRequest(String q, Provider provider, MemberStatus status, Integer page) {

    static final int Q_MAX_LENGTH = 100;
    /** 앞뒤 공백을 떼기 전의 원문에 제어문자(탭, 줄바꿈, NUL 등)가 없어야 한다. backend와 같은 규칙이다. */
    static final Pattern Q_PATTERN = Pattern.compile("\\P{Cc}*");

    public MemberSearchRequest {
        q = q == null ? "" : q.strip();
        page = page == null || page < 1 ? 1 : page;
    }

    public String pageUrl(int target) {
        return url(status, target);
    }

    String statusUrl(MemberStatus target) {
        return url(target, 1);
    }

    private String url(MemberStatus targetStatus, int targetPage) {
        UriComponentsBuilder url = UriComponentsBuilder.fromPath("/members");
        if (!q.isEmpty()) {
            url.queryParam("q", "{q}");
        }
        if (provider != null) {
            url.queryParam("provider", provider);
        }
        if (targetStatus != null) {
            url.queryParam("status", targetStatus);
        }
        if (targetPage > 1) {
            url.queryParam("page", targetPage);
        }
        return url.encode().buildAndExpand(Map.of("q", q)).toUriString();
    }
}
