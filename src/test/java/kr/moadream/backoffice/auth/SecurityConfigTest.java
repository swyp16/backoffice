package kr.moadream.backoffice.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;

import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityConfigTest {

    @Autowired
    MockMvcTester mvc;

    @Test
    void 로그인하지_않으면_로그인_화면으로_보낸다() {
        assertThat(mvc.get().uri("/").accept(MediaType.TEXT_HTML))
                .hasStatus(HttpStatus.FOUND)
                .redirectedUrl().endsWith("/login");
    }

    @Test
    void 로그인_화면에는_로그인_버튼만_있다() {
        assertThat(mvc.get().uri("/login"))
                .hasStatusOk()
                .bodyText().contains("로그인").doesNotContain("GitHub", "OAuth", "Please sign in");
    }

    @Test
    void 로그인하면_홈에_GitHub_아이디가_나온다() {
        assertThat(mvc.get().uri("/").with(oauth2Login().attributes(a -> a.put("login", "octocat"))))
                .hasStatusOk()
                .bodyText().contains("운영 관리자 · octocat", "문의 관리");
    }

    @Test
    void 권한_없음_화면은_로그인_없이_403으로_열린다() {
        assertThat(mvc.get().uri("/denied"))
                .hasStatus(HttpStatus.FORBIDDEN)
                .hasHeader("Content-Security-Policy", SecurityConfig.CSP)
                .bodyText().contains("접근 권한이 없어요", "오류 코드 403", "홈으로");
    }

    @Test
    void GitHub_로그인에_실패하면_권한_없음_화면으로_보낸다() {
        assertThat(mvc.get().uri("/login/oauth2/code/github?code=x&state=y"))
                .hasStatus(HttpStatus.FOUND)
                .redirectedUrl().isEqualTo("/denied");
    }

    @Test
    void 오류_화면에는_상태_코드만_나온다() {
        assertThat(mvc.get().uri("/error").accept(MediaType.APPLICATION_JSON))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyText().contains("요청 실패", "404").doesNotContain("Whitelabel", "timestamp", "path");
    }

    @Test
    void 서블릿_403도_권한_없음_화면을_보인다() {
        assertThat(mvc.get().uri("/error").requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 403))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyText().contains("접근 권한이 없어요", "오류 코드 403");
    }

    @Test
    void 상태_확인은_로그인_없이_열린다() {
        assertThat(mvc.get().uri("/actuator/health")).hasStatusOk().bodyJson().isEqualTo("{\"status\":\"UP\"}");
    }
}
