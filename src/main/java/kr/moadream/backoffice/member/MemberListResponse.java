package kr.moadream.backoffice.member;

import java.util.List;
import java.util.stream.IntStream;

public record MemberListResponse(List<MemberRowResponse> rows, List<StatusChipResponse> chips, long total,
        int page, int totalPages) {

    private static final int PAGE_WINDOW = 2;

    public List<Integer> pageNumbers() {
        int from = Math.max(1, page - PAGE_WINDOW);
        int to = Math.min(totalPages, page + PAGE_WINDOW);
        return IntStream.rangeClosed(from, to).boxed().toList();
    }
}
