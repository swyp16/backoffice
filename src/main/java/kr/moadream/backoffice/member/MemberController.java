package kr.moadream.backoffice.member;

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

    private final MemberService memberService;

    MemberController(MemberService memberService) {
        this.memberService = memberService;
    }

    @GetMapping
    String list(@ModelAttribute("query") MemberSearchRequest query, Model model) {
        model.addAttribute("result", memberService.search(query));
        model.addAttribute("providers", Provider.values());
        return "members/list";
    }

    @GetMapping("/{id}")
    String detail(@PathVariable String id, Model model) {
        model.addAttribute("member", memberService.get(id));
        return "members/detail";
    }

    @PostMapping("/{id}/withdraw")
    String withdraw(@PathVariable String id, @RequestParam(defaultValue = "false") boolean confirm,
            @AuthenticationPrincipal OAuth2User operator) {
        if (!confirm) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        memberService.withdraw(id, operator.getAttribute("login"));
        return "redirect:/members/{id}";
    }
}
