package kr.moadream.backoffice.faq;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import kr.moadream.backoffice.common.CommonConfig;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class FaqService {

    private static final DateTimeFormatter UPDATED_AT =
            DateTimeFormatter.ofPattern("MM.dd HH:mm").withZone(CommonConfig.KST);

    private final FaqRepository repository;

    FaqService(FaqRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public FaqPageResponse page(FaqFilter filter, String selectedId) {
        List<Faq> faqs = repository.findAllByOrderByDisplayOrderAscIdAsc();
        List<FaqResponse> rows = new ArrayList<>();
        int visible = 0;
        FaqResponse selected = null;
        FaqRequest form = null;
        for (int index = 0; index < faqs.size(); index++) {
            Faq faq = faqs.get(index);
            if (faq.isVisible()) {
                visible++;
            }
            boolean isSelected = faq.getId().equals(selectedId);
            boolean included = filter.includes(faq.isVisible());
            if (included || isSelected) {
                FaqResponse row = new FaqResponse(faq.getId(), String.format(Locale.ROOT, "FAQ-%02d", index + 1),
                        faq.getQuestion(), UPDATED_AT.format(faq.getUpdatedAt()), faq.isVisible());
                if (included) {
                    rows.add(row);
                }
                if (isSelected) {
                    selected = row;
                    form = new FaqRequest(faq.getQuestion(), faq.getAnswer(), faq.isVisible());
                }
            }
        }
        if (selectedId != null && selected == null) {
            throw faqNotFound();
        }
        return new FaqPageResponse(rows, faqs.size(), visible, faqs.size() - visible, selected, form);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public String create(FaqRequest request) {
        // 기존 순서를 읽기 전에 등록을 직렬화한다. 비어 있는 테이블에서도 같은 방식으로 동작한다.
        repository.lockForAppend();
        int nextOrder = Math.incrementExact(repository.maxDisplayOrder());
        Faq faq = new Faq(request.question(), request.answer(), request.visible(), nextOrder);
        return repository.save(faq).getId();
    }

    @Transactional
    public void update(String id, FaqRequest request) {
        Faq faq = repository.findById(id).orElseThrow(FaqService::faqNotFound);
        faq.update(request.question(), request.answer(), request.visible());
    }

    private static ResponseStatusException faqNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
