package kr.moadream.backoffice.faq;

import jakarta.servlet.http.HttpServletResponse;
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
class FaqController {

    private static final String VIEW = "faqs";
    private static final String REDIRECT = "redirect:/faqs";

    private final FaqService service;

    FaqController(FaqService service) {
        this.service = service;
    }

    @GetMapping
    String list(@RequestParam(defaultValue = "ALL") FaqFilter filter,
            @RequestParam(required = false) String id, @RequestParam(defaultValue = "false") boolean create,
            Model model) {
        return render(filter, create ? null : id, create ? new FaqRequest("", "", true) : null, model);
    }

    @PostMapping
    String create(@RequestParam(defaultValue = "ALL") FaqFilter filter, @ModelAttribute FaqRequest request,
            Model model, HttpServletResponse response, RedirectAttributes redirect) {
        if (!request.isValid()) {
            return invalid(filter, null, request, model, response);
        }
        return saved(filter, service.create(request), request.visible(), redirect);
    }

    @PostMapping("/{id}")
    String update(@PathVariable String id, @RequestParam(defaultValue = "ALL") FaqFilter filter,
            @ModelAttribute FaqRequest request, Model model, HttpServletResponse response,
            RedirectAttributes redirect) {
        if (!request.isValid()) {
            return invalid(filter, id, request, model, response);
        }
        service.update(id, request);
        return saved(filter, id, request.visible(), redirect);
    }

    private String render(FaqFilter filter, String id, FaqRequest form, Model model) {
        FaqPageResponse page = service.page(filter, id);
        model.addAttribute("filter", filter.name());
        model.addAttribute("page", page);
        model.addAttribute("form", form == null ? page.form() : form);
        return VIEW;
    }

    private String invalid(FaqFilter filter, String id, FaqRequest request, Model model,
            HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        model.addAttribute("formError", "질문과 답변을 입력하고 노출 여부를 선택해 주세요.");
        return render(filter, id, request, model);
    }

    private String saved(FaqFilter filter, String id, boolean visible, RedirectAttributes redirect) {
        redirect.addAttribute("filter", filter.includes(visible) ? filter.name() : FaqFilter.ALL.name());
        redirect.addAttribute("id", id);
        return REDIRECT;
    }
}
