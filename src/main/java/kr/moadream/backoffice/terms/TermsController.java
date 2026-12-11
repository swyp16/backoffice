package kr.moadream.backoffice.terms;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.Serializable;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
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
@RequestMapping("/terms")
class TermsController {

    /** backend 약관 ID 규칙(NanoID 12자)과 같다. 아니면 backend를 부르지 않고 없는 약관으로 본다. */
    private static final Pattern TERMS_ID = Pattern.compile("[0-9A-Za-z]{12}");
    private static final String FORM = "terms/new";
    /** 세션에는 마지막으로 그린 등록 폼의 토큰 하나만 둔다. 다른 탭에 먼저 연 폼은 쓸 수 없다. */
    private static final String FORM_TOKEN = TermsController.class.getName() + ".formToken";

    private final TermsService termsService;

    TermsController(TermsService termsService) {
        this.termsService = termsService;
    }

    @GetMapping
    String list(@RequestParam(defaultValue = "TERMS_OF_SERVICE") TermsType type,
            @RequestParam(defaultValue = "1") int page, Model model) {
        model.addAttribute("result", termsService.list(type, Math.max(page, 1)));
        model.addAttribute("types", TermsType.values());
        return "terms/list";
    }

    @GetMapping("/{id}")
    String detail(@PathVariable String id, Model model) {
        if (!TERMS_ID.matcher(id).matches()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("terms", termsService.get(id));
        return "terms/detail";
    }

    @GetMapping("/new")
    String form(@RequestParam(defaultValue = "TERMS_OF_SERVICE") TermsType type, HttpSession session, Model model) {
        model.addAttribute("form", new TermsRegisterRequest(type, null, null, false));
        return form(session, model);
    }

    /**
     * 확인 체크가 없거나, 토큰이 맞지 않거나(이미 보낸 폼), backend가 받지 않은 요청은 입력값을 그대로 둔 폼으로 돌려준다.
     * 토큰은 backend를 부르기 전에 한 번만 꺼낼 수 있어서, 같은 폼을 다시 보내도 backend에는 한 번만 간다.
     */
    @PostMapping
    String register(@ModelAttribute("form") TermsRegisterRequest form, @RequestParam(required = false) String token,
            @AuthenticationPrincipal OAuth2User operator, HttpSession session, Model model,
            HttpServletResponse response, RedirectAttributes redirect) {
        if (form.type() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        if (!form.confirm()) {
            return rejected(HttpStatus.BAD_REQUEST, "되돌릴 수 없음을 확인해 주세요.", session, model, response);
        }
        if (!takeToken(session, token)) {
            return rejected(HttpStatus.CONFLICT, "이미 처리된 요청일 수 있음. 목록에서 새 버전이 등록됐는지 확인해 주세요.",
                    session, model, response);
        }
        TermsService.Rejection rejection = termsService.register(form, operator.getAttribute("login"));
        if (rejection == TermsService.Rejection.INVALID) {
            return rejected(HttpStatus.BAD_REQUEST, "등록하지 못함. 원문(공백만은 안 됨, 50,000자까지, "
                    + "줄바꿈·탭 밖의 제어문자 불가)과 시행일을 확인해 주세요.", session, model, response);
        }
        if (rejection == TermsService.Rejection.CONFLICT) {
            return rejected(HttpStatus.CONFLICT, "다른 등록과 겹쳐 등록하지 못함. 지금 버전을 확인하고 다시 등록해 주세요.",
                    session, model, response);
        }
        redirect.addAttribute("type", form.type());
        return "redirect:/terms";
    }

    private static String rejected(HttpStatus status, String notice, HttpSession session, Model model,
            HttpServletResponse response) {
        response.setStatus(status.value());
        model.addAttribute("notice", notice);
        return form(session, model);
    }

    /** 새 토큰을 세션과 폼에 싣는다. 앞서 낸 토큰은 쓸 수 없게 된다. */
    private static String form(HttpSession session, Model model) {
        String token = UUID.randomUUID().toString();
        session.setAttribute(FORM_TOKEN, new FormToken(token, new AtomicBoolean()));
        model.addAttribute("token", token);
        return FORM;
    }

    /** 같은 토큰으로 동시에 와도 compareAndSet이 하나만 통과시킨다. */
    private static boolean takeToken(HttpSession session, String token) {
        return session.getAttribute(FORM_TOKEN) instanceof FormToken issued && issued.value().equals(token)
                && issued.used().compareAndSet(false, true);
    }

    private record FormToken(String value, AtomicBoolean used) implements Serializable {
    }
}
