package kr.moadream.backoffice.inquiry;

import java.util.List;

public record InquiryListResponse(List<InquiryRowResponse> rows, long totalCount, int totalPages) {
}
