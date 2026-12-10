package kr.moadream.backoffice.member;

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
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequestMapping("/members")
class MemberController {

    /** backend 회원 ID 규칙(NanoID 12자)과 같다. 아니면 backend를 부르지 않고 없는 회원으로 본다. */
    private static final Pattern MEMBER_ID = Pattern.compile("[0-9A-Za-z]{12}");

    private final MemberService memberService;

    MemberController(MemberService memberService) {
        this.memberService = memberService;
    }

    @GetMapping
    String list(@RequestParam(required = false) String q, @ModelAttribute("query") MemberSearchRequest query,
            Model model) {
        if (query.q().length() > MemberSearchRequest.Q_MAX_LENGTH
                || q != null && !MemberSearchRequest.Q_PATTERN.matcher(q).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        model.addAttribute("result", memberService.search(query));
        model.addAttribute("providers", Provider.values());
        return "members/list";
    }

    @GetMapping("/{id}")
    String detail(@PathVariable String id, Model model) {
        requireMemberId(id);
        model.addAttribute("member", memberService.get(id));
        return "members/detail";
    }

    @PostMapping("/{id}/withdraw")
    String withdraw(@PathVariable String id, @RequestParam(defaultValue = "false") boolean confirm,
            @AuthenticationPrincipal OAuth2User operator) {
        requireMemberId(id);
        if (!confirm) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        memberService.withdraw(id, operator.getAttribute("login"));
        return "redirect:/members/{id}";
    }

    private static void requireMemberId(String id) {
        if (!MEMBER_ID.matcher(id).matches()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }
}
