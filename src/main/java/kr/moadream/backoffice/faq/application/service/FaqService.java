package kr.moadream.backoffice.faq.application.service;

import java.util.ArrayList;
import java.util.List;
import kr.moadream.backoffice.faq.application.port.in.FaqUseCase;
import kr.moadream.backoffice.faq.application.port.outbound.FaqAdminApi;

public class FaqService implements FaqUseCase {

    private final FaqAdminApi api;

    public FaqService(FaqAdminApi api) {
        this.api = api;
    }

    @Override
    public FaqList list(FaqFilter filter) {
        List<FaqData> faqs = api.list();
        List<FaqData> rows = new ArrayList<>();
        int visible = 0;
        for (FaqData faq : faqs) {
            if (faq.visible()) {
                visible++;
            }
            if (filter.includes(faq.visible())) {
                rows.add(faq);
            }
        }
        return new FaqList(List.copyOf(rows), faqs.size(), visible, faqs.size() - visible);
    }

    @Override
    public FaqData detail(String id) {
        return api.detail(id);
    }

    @Override
    public FaqData create(String question, String answer) {
        return api.create(question, answer);
    }

    @Override
    public FaqData update(String id, String question, String answer) {
        return api.update(id, question, answer);
    }

    @Override
    public FaqData changeVisibility(String id, boolean visible) {
        return api.changeVisibility(id, visible);
    }
}
