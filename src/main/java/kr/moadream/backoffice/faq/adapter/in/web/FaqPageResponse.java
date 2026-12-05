package kr.moadream.backoffice.faq.adapter.in.web;

import java.util.List;

record FaqPageResponse(List<FaqResponse> rows, int total, int visible, int hidden) {
}
