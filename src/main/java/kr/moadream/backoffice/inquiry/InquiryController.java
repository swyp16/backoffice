package kr.moadream.backoffice.inquiry;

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
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/inquiries")
class InquiryController {

    private static final Pattern INQUIRY_ID = Pattern.compile("[0-9A-Za-z]{12}");

    private final InquiryService inquiries;

    InquiryController(InquiryService inquiries) {
        this.inquiries = inquiries;
    }

    @GetMapping
    String list(@ModelAttribute("query") InquiryListRequest query, Model model) {
        validate(query);
        model.addAttribute("form", new InquiryAnswerRequest(null));
        return show(query, model);
    }

    @PostMapping("/{id}/answer")
    String answer(@PathVariable String id, @ModelAttribute("query") InquiryListRequest filters,
            @ModelAttribute("form") InquiryAnswerRequest form, @AuthenticationPrincipal OAuth2User operator,
            Model model, RedirectAttributes redirect) {
        InquiryListRequest query = new InquiryListRequest(filters.status(), filters.category(), filters.page(), id);
        validate(query);
        InquiryService.AnswerResult result = form.answer().isBlank()
                ? InquiryService.AnswerResult.INVALID
                : inquiries.answer(id, form, operator.getAttribute("login"));
        if (result == InquiryService.AnswerResult.INVALID) {
            model.addAttribute("query", query);
            model.addAttribute("answerError", "답변을 확인해 주세요. 공백만 입력할 수 없습니다.");
            return show(query, model);
        }

        redirect.addAttribute("id", id);
        redirect.addAttribute("status", query.status());
        redirect.addAttribute("category", query.category());
        redirect.addAttribute("page", query.page());
        redirect.addFlashAttribute("notice", result == InquiryService.AnswerResult.ALREADY_ANSWERED
                ? "이미 답변이 등록되었습니다." : "답변을 등록했습니다.");
        return "redirect:/inquiries";
    }

    private String show(InquiryListRequest query, Model model) {
        if (query.id() != null) {
            model.addAttribute("inquiry", inquiries.detail(query.id()));
        }
        InquiryListResponse result = inquiries.list(query);
        model.addAttribute("result", result);
        model.addAttribute("previousPage", Math.min(query.page() - 1, result.totalPages()));
        model.addAttribute("statuses", InquiryStatus.values());
        model.addAttribute("categories", InquiryCategory.values());
        return "inquiries/list";
    }

    private static void validate(InquiryListRequest query) {
        if (query.id() != null && !INQUIRY_ID.matcher(query.id()).matches()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (query.page() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
    }
}
