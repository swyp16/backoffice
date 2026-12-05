package kr.moadream.backoffice.faq.adapter.in.web;

import jakarta.servlet.http.HttpServletResponse;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import kr.moadream.backoffice.common.CommonConfig;
import kr.moadream.backoffice.faq.application.port.in.FaqAccessException;
import kr.moadream.backoffice.faq.application.port.in.FaqUseCase;
import kr.moadream.backoffice.faq.application.port.in.FaqUseCase.FaqData;
import kr.moadream.backoffice.faq.application.port.in.FaqUseCase.FaqFilter;
import kr.moadream.backoffice.faq.application.port.in.FaqUseCase.FaqList;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/faqs")
@ConditionalOnProperty(name = "backoffice.faq.enabled", havingValue = "true")
class FaqController {

    private static final String VIEW = "faqs";
    private static final String REDIRECT = "redirect:/faqs";
    private static final DateTimeFormatter UPDATED_AT =
            DateTimeFormatter.ofPattern("MM.dd HH:mm").withZone(CommonConfig.KST);

    private final FaqUseCase service;

    FaqController(FaqUseCase service) {
        this.service = service;
    }

    @GetMapping
    String list(@RequestParam(defaultValue = "ALL") FaqFilter filter,
            @RequestParam(required = false) String id, @RequestParam(defaultValue = "false") boolean create,
            Model model, HttpServletResponse response) {
        if (create) {
            return render(filter, null, new FaqRequest("", ""), model, response);
        }
        FaqRequest form = null;
        if (id != null) {
            try {
                FaqData detail = service.detail(id);
                model.addAttribute("selected", row(detail));
                form = new FaqRequest(detail.question(), detail.answer());
            } catch (FaqAccessException exception) {
                response.setStatus(status(exception).value());
                model.addAttribute("actionError", message(exception, false));
            }
        }
        return render(filter, id, form, model, response);
    }

    @PostMapping
    String create(@RequestParam(defaultValue = "ALL") FaqFilter filter, @ModelAttribute FaqRequest request,
            Model model, HttpServletResponse response, RedirectAttributes redirect) {
        return save(filter, null, request, model, response, redirect);
    }

    @PostMapping("/{id}")
    String update(@PathVariable String id, @RequestParam(defaultValue = "ALL") FaqFilter filter,
            @ModelAttribute FaqRequest request, Model model, HttpServletResponse response,
            RedirectAttributes redirect) {
        return save(filter, id, request, model, response, redirect);
    }

    @PostMapping("/{id}/visibility")
    String visibility(@PathVariable String id, @RequestParam boolean visible,
            @RequestParam(defaultValue = "ALL") FaqFilter filter, RedirectAttributes redirect) {
        try {
            FaqData saved = service.changeVisibility(id, visible);
            return saved(filter, saved, saved.visible() ? "FAQ를 노출했습니다." : "FAQ를 숨겼습니다.", redirect);
        } catch (FaqAccessException exception) {
            redirect.addAttribute("filter", filter.name());
            redirect.addFlashAttribute("actionError", message(exception, true));
            return REDIRECT;
        }
    }

    private String save(FaqFilter filter, String id, FaqRequest request, Model model, HttpServletResponse response,
            RedirectAttributes redirect) {
        if (!request.isValid()) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            model.addAttribute("formError", "질문과 답변을 입력해 주세요.");
        } else {
            try {
                FaqData saved = id == null
                        ? service.create(request.question(), request.answer())
                        : service.update(id, request.question(), request.answer());
                return saved(filter, saved, id == null ? "FAQ를 등록했습니다." : "FAQ를 수정했습니다.", redirect);
            } catch (FaqAccessException exception) {
                response.setStatus(status(exception).value());
                model.addAttribute("formError", message(exception, true));
            }
        }
        return render(filter, id, request, model, response);
    }

    private String render(FaqFilter filter, String id, FaqRequest form, Model model, HttpServletResponse response) {
        model.addAttribute("filter", filter.name());
        model.addAttribute("editId", id);
        model.addAttribute("form", form);
        try {
            FaqList page = service.list(filter);
            model.addAttribute("page", new FaqPageResponse(page.rows().stream().map(FaqController::row).toList(),
                    page.total(), page.visible(), page.hidden()));
        } catch (FaqAccessException exception) {
            if (response.getStatus() < 400) {
                response.setStatus(HttpStatus.BAD_GATEWAY.value());
            }
            model.addAttribute("listError", message(exception, false));
        }
        return VIEW;
    }

    private static FaqResponse row(FaqData faq) {
        return new FaqResponse(faq.id(), String.format(Locale.ROOT, "FAQ-%02d", (long) faq.displayOrder() + 1),
                faq.question(), UPDATED_AT.format(faq.updatedAt()), faq.visible());
    }

    private static String saved(FaqFilter filter, FaqData faq, String message, RedirectAttributes redirect) {
        redirect.addAttribute("filter", filter.includes(faq.visible()) ? filter.name() : FaqFilter.ALL.name());
        redirect.addAttribute("id", faq.id());
        redirect.addFlashAttribute("successMessage", message);
        return REDIRECT;
    }

    private static HttpStatus status(FaqAccessException exception) {
        return switch (exception.reason()) {
            case INVALID_INPUT -> HttpStatus.BAD_REQUEST;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case ACCESS_DENIED, UNAVAILABLE -> HttpStatus.BAD_GATEWAY;
        };
    }

    private static String message(FaqAccessException exception, boolean writing) {
        return switch (exception.reason()) {
            case INVALID_INPUT -> "FAQ 입력값을 확인해 주세요.";
            case NOT_FOUND -> "FAQ를 찾을 수 없습니다.";
            case ACCESS_DENIED -> "백엔드 FAQ API에 접근할 수 없습니다.";
            case UNAVAILABLE -> writing
                    ? "저장 결과를 확인할 수 없습니다. 다시 제출하기 전에 FAQ 목록을 확인해 주세요."
                    : "FAQ를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.";
        };
    }
}
