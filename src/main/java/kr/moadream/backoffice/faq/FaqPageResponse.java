package kr.moadream.backoffice.faq;

import java.util.List;

record FaqPageResponse(
        List<FaqResponse> rows, int total, int visible, int hidden, FaqResponse selected, FaqRequest form) {
}
