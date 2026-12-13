package kr.moadream.backoffice.funding;

import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 목록 화면의 검색 조건. page는 1부터 센다.
 */
public record FundingSearchRequest(String q, FundingStatus status, FundingType type, String ownerId, Integer page) {

    static final int Q_MAX_LENGTH = 100;
    /** 앞뒤 공백을 떼기 전의 원문에 제어문자(탭, 줄바꿈, NUL 등)가 없어야 한다. backend와 같은 규칙이다. */
    static final Pattern Q_PATTERN = Pattern.compile("\\P{Cc}*");
    /** backend 회원 ID 규칙(NanoID 12자)과 같다. */
    static final Pattern OWNER_ID_PATTERN = Pattern.compile("[0-9A-Za-z]{12}");

    public FundingSearchRequest {
        q = q == null ? "" : q.strip();
        ownerId = ownerId == null ? "" : ownerId.strip();
        page = page == null || page < 1 ? 1 : page;
    }

    public String pageUrl(int target) {
        UriComponentsBuilder url = UriComponentsBuilder.fromPath("/fundings");
        if (!q.isEmpty()) {
            url.queryParam("q", "{q}");
        }
        if (status != null) {
            url.queryParam("status", status);
        }
        if (type != null) {
            url.queryParam("type", type);
        }
        if (!ownerId.isEmpty()) {
            url.queryParam("ownerId", ownerId);
        }
        if (target > 1) {
            url.queryParam("page", target);
        }
        return url.encode().buildAndExpand(Map.of("q", q)).toUriString();
    }
}
