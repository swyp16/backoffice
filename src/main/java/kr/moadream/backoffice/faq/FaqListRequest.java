package kr.moadream.backoffice.faq;

import java.util.HashMap;
import java.util.Map;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 목록 화면의 조건. id는 오른쪽 패널에서 고친 FAQ다. 없으면 패널은 등록 폼이다.
 */
public record FaqListRequest(FaqStatus status, String id) {

    public String url(FaqStatus targetStatus, String targetId) {
        UriComponentsBuilder url = UriComponentsBuilder.fromPath("/faqs");
        Map<String, String> variables = new HashMap<>();
        if (targetStatus != null) {
            url.queryParam("status", targetStatus);
        }
        if (targetId != null) {
            url.queryParam("id", "{id}");
            variables.put("id", targetId);
        }
        return url.encode().buildAndExpand(variables).toUriString();
    }
}
