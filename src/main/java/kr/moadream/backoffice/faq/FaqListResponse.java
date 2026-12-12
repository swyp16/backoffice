package kr.moadream.backoffice.faq;

import java.util.List;

/**
 * selected는 필터와 상관없이 고른 FAQ다. 고르지 않았으면 null이다.
 */
public record FaqListResponse(List<FaqRowResponse> rows, List<FaqChipResponse> chips, FaqRowResponse selected) {
}
