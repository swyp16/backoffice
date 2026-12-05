package kr.moadream.backoffice.faq.application.port.in;

import java.time.Instant;
import java.util.List;

public interface FaqUseCase {

    FaqList list(FaqFilter filter);

    FaqData detail(String id);

    FaqData create(String question, String answer);

    FaqData update(String id, String question, String answer);

    FaqData changeVisibility(String id, boolean visible);

    enum FaqFilter {
        ALL, VISIBLE, HIDDEN;

        public boolean includes(boolean visible) {
            return this == ALL || (this == VISIBLE) == visible;
        }
    }

    record FaqList(List<FaqData> rows, int total, int visible, int hidden) {
    }

    record FaqData(String id, String question, String answer, int displayOrder, boolean visible, Instant updatedAt) {
    }
}
