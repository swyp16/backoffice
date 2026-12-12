package kr.moadream.backoffice.terms;

import java.util.List;
import java.util.stream.IntStream;

public record TermsListResponse(TermsType type, List<TermsRowResponse> rows, long total, int page, int totalPages) {

    private static final int PAGE_WINDOW = 2;

    /** 범위 밖 페이지면 마지막 페이지 둘레의 번호를 보인다. */
    public List<Integer> pageNumbers() {
        int current = Math.min(page, totalPages);
        int from = Math.max(1, current - PAGE_WINDOW);
        int to = Math.min(totalPages, current + PAGE_WINDOW);
        return IntStream.rangeClosed(from, to).boxed().toList();
    }

    public int previousPage() {
        return Math.min(page - 1, totalPages);
    }
}
