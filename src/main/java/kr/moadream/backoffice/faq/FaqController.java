package kr.moadream.backoffice.faq;

import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequestMapping("/faqs")
class FaqController {

    /** backend FAQ ID 규칙(NanoID 12자)과 같다. 아니면 backend를 부르지 않고 없는 FAQ로 본다. */
    private static final Pattern FAQ_ID = Pattern.compile("[0-9A-Za-z]{12}");
    private static final String LIST = "faqs/list";

    private final FaqService faqService;

    FaqController(FaqService faqService) {
        this.faqService = faqService;
    }

    @GetMapping
    String list(@ModelAttribute("query") FaqListRequest query, Model model) {
        FaqListResponse result = load(query, model);
        FaqRowResponse selected = result.selected();
        model.addAttribute("form", selected == null ? new FaqRequest(null, null)
                : new FaqRequest(selected.question(), selected.answer()));
        return LIST;
    }

    @PostMapping
    String create(@ModelAttribute("form") FaqRequest form, @AuthenticationPrincipal OAuth2User operator,
            RedirectAttributes redirect, Model model) {
        try {
            redirect.addAttribute("id", faqService.create(form, operator.getAttribute("login")));
            return "redirect:/faqs";
        } catch (FaqService.InvalidInputException e) {
            return invalid(new FaqListRequest(null, null), model);
        }
    }

    /** status는 폼을 연 목록의 필터다. 처리 뒤에도 그 필터로 돌아간다. */
    @PostMapping("/{id}")
    String update(@PathVariable String id, @ModelAttribute("form") FaqRequest form,
            @RequestParam(required = false) FaqStatus status, @AuthenticationPrincipal OAuth2User operator,
            Model model) {
        requireFaqId(id);
        FaqListRequest query = new FaqListRequest(status, id);
        try {
            faqService.update(id, form, operator.getAttribute("login"));
            return "redirect:" + query.url(status, id);
        } catch (FaqService.InvalidInputException e) {
            return invalid(query, model);
        }
    }

    @PostMapping("/{id}/visibility")
    String visibility(@PathVariable String id, @RequestParam boolean visible,
            @RequestParam(required = false) FaqStatus status, @AuthenticationPrincipal OAuth2User operator) {
        requireFaqId(id);
        faqService.changeVisibility(id, visible, operator.getAttribute("login"));
        return "redirect:" + new FaqListRequest(status, id).url(status, id);
    }

    /** backend가 거절한 입력을 그대로 둔 채 폼을 다시 보인다. */
    private String invalid(FaqListRequest query, Model model) {
        model.addAttribute("query", query);
        load(query, model);
        model.addAttribute("invalid", true);
        return LIST;
    }

    private FaqListResponse load(FaqListRequest query, Model model) {
        if (query.id() != null) {
            requireFaqId(query.id());
        }
        FaqListResponse result = faqService.list(query);
        if (query.id() != null && result.selected() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("result", result);
        return result;
    }

    private static void requireFaqId(String id) {
        if (!FAQ_ID.matcher(id).matches()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }
}
