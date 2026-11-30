package kr.moadream.backoffice.auth;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
class OperatorModelAdvice {

    @ModelAttribute("operator")
    String operator(@AuthenticationPrincipal OAuth2User user) {
        return user == null ? null : user.getAttribute("login");
    }
}
