package kr.moadream.backoffice.member;

import java.util.Map;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 목록 화면의 검색 조건. page는 1부터 센다.
 */
public record MemberSearchRequest(String q, Provider provider, MemberStatus status, String sort, Integer page) {

    static final String NEWEST = "newest";
    static final String OLDEST = "oldest";

    public MemberSearchRequest {
        q = q == null ? "" : q.strip();
        sort = OLDEST.equals(sort) ? OLDEST : NEWEST;
        page = page == null || page < 1 ? 1 : page;
    }

    boolean oldestFirst() {
        return OLDEST.equals(sort);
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
        if (oldestFirst()) {
            url.queryParam("sort", OLDEST);
        }
        if (targetPage > 1) {
            url.queryParam("page", targetPage);
        }
        return url.encode().buildAndExpand(Map.of("q", q)).toUriString();
    }
}
