package kr.moadream.backoffice.faq;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import kr.moadream.backoffice.common.BackendClientConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.client.RestClient;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class FaqControllerTest {

    private static final String KEY = "test-key";
    private static final String BACKEND = "http://backend.test/v1/admin/faqs";
    private static final String SHIPPING = faq("faq000000001", "송금은 언제 확인되나요?", "개설자가 확인하면\\n바로 바뀌어요.",
            true, "2026-12-05T06:00:00Z");
    private static final String REFUND = faq("faq000000002", "환불되나요?", "앱에서는 환불하지 않아요.", false,
            "2026-12-05T07:30:00.123456Z");
    private static final String CODE = faq("faq000000003", "참여코드를 잃어버렸어요", "개설자에게 다시 받아 주세요.", true,
            "2026-12-06T00:00:00Z");

    @TestConfiguration(proxyBeanMethods = false)
    static class MockBackend {

        private final RestClient.Builder builder;

        MockBackend(RestClient.Builder builder) {
            this.builder = builder;
        }

        @Bean
        MockRestServiceServer backend() {
            return MockRestServiceServer.bindTo(builder).build();
        }

        @Bean
        @Primary
        RestClient testBackendClient(MockRestServiceServer backend) {
            return new BackendClientConfig().backendClient(builder, "http://backend.test", KEY);
        }
    }

    @Autowired
    MockMvcTester mvc;

    @Autowired
    MockRestServiceServer backend;

    @BeforeEach
    void setUp() {
        backend.reset();
    }

    @AfterEach
    void verifyBackend() {
        backend.verify();
    }

    @Test
    void 왼쪽_메뉴에서_FAQ_관리가_선택된다() {
        expectList(SHIPPING);

        assertThat(get("/faqs")).hasStatusOk().bodyText()
                .containsPattern("class=\"menu-item is-active\"\\s+aria-current=\"page\" href=\"/faqs\">FAQ 관리");
    }

    @Test
    void 목록은_backend_순서대로_그리고_노출_상태별_건수를_보여준다() {
        expectList(SHIPPING, REFUND, CODE);

        String body = body(get("/faqs"));
        assertThat(body.indexOf("송금은 언제")).isLessThan(body.indexOf("환불되나요?"));
        assertThat(body.indexOf("환불되나요?")).isLessThan(body.indexOf("참여코드를 잃어버렸어요"));
        assertThat(body).contains("전체 3", "노출 2", "숨김 1", "3건", "2026.12.05 15:00", "2026.12.05 16:30")
                .containsPattern("<span class=\"badge is-muted\">숨김</span>")
                .contains("href=\"/faqs?status=HIDDEN\"", "href=\"/faqs?id=faq000000002\"");
    }

    @Test
    void 필터는_목록만_거르고_건수는_전체로_센다() {
        expectList(SHIPPING, REFUND, CODE);
        expectList(SHIPPING, REFUND, CODE);

        assertThat(body(get("/faqs?status=HIDDEN"))).contains("환불되나요?", "전체 3", "노출 2", "숨김 1", "1건")
                .doesNotContain("송금은 언제", "참여코드를 잃어버렸어요")
                .containsPattern("class=\"chip is-active\"\\s+aria-current=\"true\" href=\"/faqs\\?status=HIDDEN\">숨김 1");
        assertThat(body(get("/faqs?status=VISIBLE"))).contains("송금은 언제", "참여코드를 잃어버렸어요", "2건")
                .doesNotContain("환불되나요?");
    }

    @Test
    void FAQ가_없으면_빈_행과_등록_폼을_보여준다() {
        expectList();

        assertThat(body(get("/faqs"))).contains("FAQ 없음", "전체 0", "노출 0", "숨김 0", "0건", "등록하면 바로 노출")
                .contains("action=\"/faqs\"")
                .containsPattern("<textarea id=\"question\" name=\"question\" rows=\"2\" maxlength=\"50\" required>\n</textarea>")
                .containsPattern("<textarea id=\"answer\" name=\"answer\" rows=\"10\" maxlength=\"500\" required>\n</textarea>")
                .doesNotContain("null")
                .doesNotContain("id=\"visibility\"");
    }

    @Test
    void 고른_FAQ는_필터와_상관없이_수정_폼과_노출_전환_버튼을_보여준다() {
        expectList(SHIPPING, REFUND, CODE);
        expectList(SHIPPING, REFUND, CODE);

        assertThat(body(get("/faqs?status=VISIBLE&id=faq000000002")))
                .contains("action=\"/faqs/faq000000002\"", "action=\"/faqs/faq000000002/visibility\"",
                        "<input type=\"hidden\" name=\"visible\" value=\"true\">", ">노출하기</button>",
                        "앱에서는 환불하지 않아요.", "href=\"/faqs?status=VISIBLE\"")
                .doesNotContain("<a href=\"/faqs?status=VISIBLE&amp;id=faq000000002\"");
        assertThat(body(get("/faqs?id=faq000000001")))
                .containsPattern("<tr class=\"is-selected\">\\s*<td><a href=\"/faqs\\?id=faq000000001\"")
                .contains("<input type=\"hidden\" name=\"visible\" value=\"false\">", ">숨기기</button>",
                        "required>\n개설자가 확인하면\n바로 바뀌어요.</textarea>");
    }

    @Test
    void 운영자가_넣은_글은_escape되어_나온다() {
        String script = faq("faq000000009", "<script>alert(1)</script>", "<img src=x onerror=alert(1)>&", true,
                "2026-12-05T06:00:00Z");
        expectList(script);

        assertThat(body(get("/faqs?id=faq000000009")))
                .contains("&lt;script&gt;alert(1)&lt;/script&gt;", "&lt;img src=x onerror=alert(1)&gt;&amp;")
                .doesNotContain("<script>", "<img");
    }

    @Test
    void 등록은_backend에_한_번_보내고_새_FAQ로_돌아간다(CapturedOutput output) {
        expect(BACKEND, HttpMethod.POST)
                .andExpect(content().json("{\"question\":\"질문\",\"answer\":\"줄\\n바꿈\"}", JsonCompareMode.STRICT))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
                        .body(faq("faq000000004", "질문", "줄\\n바꿈", true, "2026-12-11T00:00:00Z")));

        assertThat(post("/faqs").param("question", "질문").param("answer", "줄\n바꿈"))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().isEqualTo("/faqs?id=faq000000004");
        assertThat(output).contains("FAQ 등록 요청: operator=octocat", "FAQ 등록: faqId=faq000000004, operator=octocat")
                .doesNotContain("바꿈", KEY);
    }

    @Test
    void 수정은_질문과_답변을_backend에_보내고_그_FAQ로_돌아간다(CapturedOutput output) {
        expect(BACKEND + "/faq000000001", HttpMethod.PATCH)
                .andExpect(content().json("{\"question\":\"새 질문\",\"answer\":\"새 답변\"}", JsonCompareMode.STRICT))
                .andRespond(withSuccess(SHIPPING, MediaType.APPLICATION_JSON));

        assertThat(post("/faqs/faq000000001").param("question", "새 질문").param("answer", "새 답변"))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().isEqualTo("/faqs?id=faq000000001");
        assertThat(output).contains("FAQ 수정: faqId=faq000000001, operator=octocat").doesNotContain("새 답변");
    }

    /** 브라우저는 textarea 줄바꿈을 CRLF로 보낸다. CRLF만 LF로 바꾸고 홀로 있는 CR·LF와 공백은 그대로 보낸다. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "'q\\r\\n'|'b499\\r\\n'|'q\\n'|'b499\\n'",
            "'a\\r\\nb\\r\\n\\r\\nc'|'\\r\\n\\r\\nx\\r\\n'|'a\\nb\\n\\nc'|'\\n\\nx\\n'",
            "' a\\rb '|'a\\nb\\r'|' a\\rb '|'a\\nb\\r'"
    })
    void 질문과_답변의_CRLF는_LF로_바꿔_보낸다(String question, String answer, String sentQuestion, String sentAnswer) {
        String q = unescape(question);
        String a = unescape(answer);
        expect(BACKEND + "/faq000000001", HttpMethod.PATCH)
                .andExpect(jsonPath("$.question").value(unescape(sentQuestion)))
                .andExpect(jsonPath("$.answer").value(unescape(sentAnswer)))
                .andRespond(withSuccess(SHIPPING, MediaType.APPLICATION_JSON));

        assertThat(post("/faqs/faq000000001").param("question", q).param("answer", a))
                .hasStatus(HttpStatus.FOUND);
    }

    @Test
    void 줄바꿈이_든_500자_답변은_LF로_세어_500자로_간다() {
        expect(BACKEND, HttpMethod.POST)
                .andExpect(jsonPath("$.answer").value("b".repeat(499) + "\n"))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
                        .body(faq("faq000000004", "q", "b", true, "2026-12-11T00:00:00Z")));

        assertThat(post("/faqs").param("question", "q").param("answer", "b".repeat(499) + "\r\n"))
                .hasStatus(HttpStatus.FOUND);
    }

    @Test
    void 숨김_필터에서_고친_FAQ는_처리_뒤에도_숨김_필터로_돌아간다() {
        expectList(SHIPPING, REFUND);
        expect(BACKEND + "/faq000000002", HttpMethod.PATCH).andRespond(withSuccess(REFUND, MediaType.APPLICATION_JSON));
        expect(BACKEND + "/faq000000002/visibility", HttpMethod.PATCH)
                .andRespond(withSuccess(REFUND, MediaType.APPLICATION_JSON));

        assertThat(body(get("/faqs?status=HIDDEN&id=faq000000002")))
                .containsPattern("<input type=\"hidden\" name=\"status\"\\s+value=\"HIDDEN\">")
                .containsPattern("name=\"visible\" value=\"true\">\\s*<input type=\"hidden\" name=\"status\" value=\"HIDDEN\">");
        assertThat(post("/faqs/faq000000002").param("question", "q").param("answer", "a").param("status", "HIDDEN"))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().isEqualTo("/faqs?status=HIDDEN&id=faq000000002");
        assertThat(post("/faqs/faq000000002/visibility").param("visible", "true").param("status", "HIDDEN"))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().isEqualTo("/faqs?status=HIDDEN&id=faq000000002");
    }

    @Test
    void 숨김_필터에서_입력이_거절되면_숨김_필터_그대로_폼으로_돌아온다() {
        expect(BACKEND + "/faq000000002", HttpMethod.PATCH).andRespond(badRequest());
        expectList(SHIPPING, REFUND);

        assertThat(body(post("/faqs/faq000000002").param("question", " ").param("answer", "a")
                .param("status", "HIDDEN").exchange()))
                .contains("저장하지 못함", "1건")
                .doesNotContain("송금은 언제")
                .containsPattern("class=\"chip is-active\"\\s+aria-current=\"true\" "
                        + "href=\"/faqs\\?status=HIDDEN&amp;id=faq000000002\">숨김 1")
                .containsPattern("<input type=\"hidden\" name=\"status\"\\s+value=\"HIDDEN\">");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ALL", "hidden", "HIDDEN&x=1", "//evil.example"})
    void 허용하지_않는_필터_값은_backend를_부르지_않고_400이다(String status) {
        assertThat(mvc.get().uri("/faqs").param("status", status).with(operator())).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("/faqs/faq000000002").param("question", "q").param("answer", "a").param("status", status))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("/faqs/faq000000002/visibility").param("visible", "true").param("status", status))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void 등록_뒤에는_새_FAQ가_보이도록_필터를_두지_않는다() {
        expect(BACKEND, HttpMethod.POST).andRespond(withStatus(HttpStatus.CREATED)
                .contentType(MediaType.APPLICATION_JSON)
                .body(faq("faq000000004", "q", "a", true, "2026-12-11T00:00:00Z")));

        assertThat(post("/faqs").param("question", "q").param("answer", "a").param("status", "HIDDEN"))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().isEqualTo("/faqs?id=faq000000004");
    }

    private static String unescape(String text) {
        return text.replace("b499", "b".repeat(499)).replace("\\r", "\r").replace("\\n", "\n");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void 노출_전환은_요청한_상태를_backend에_보낸다(boolean visible, CapturedOutput output) {
        expect(BACKEND + "/faq000000002/visibility", HttpMethod.PATCH)
                .andExpect(content().json("{\"visible\":" + visible + "}", JsonCompareMode.STRICT))
                .andRespond(withSuccess(REFUND, MediaType.APPLICATION_JSON));

        assertThat(post("/faqs/faq000000002/visibility").param("visible", String.valueOf(visible)))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().isEqualTo("/faqs?id=faq000000002");
        assertThat(output).contains("FAQ 노출 변경: faqId=faq000000002, visible=" + visible + ", operator=octocat");
    }

    @Test
    void 등록_입력을_backend가_거절하면_입력을_유지한_채_폼으로_돌아온다(CapturedOutput output) {
        expect(BACKEND, HttpMethod.POST).andRespond(badRequest());
        expectList(SHIPPING);

        assertThat(body(post("/faqs").param("question", "질".repeat(51)).param("answer", "<b>답</b>").exchange()))
                .contains("저장하지 못함", "role=\"alert\"", "action=\"/faqs\"", "질".repeat(51) + "</textarea>",
                        "&lt;b&gt;답&lt;/b&gt;</textarea>", "송금은 언제");
        assertThat(output).contains("FAQ 입력 거절: operator=octocat").doesNotContain("질".repeat(51));
    }

    @Test
    void 수정_입력을_backend가_거절하면_그_FAQ의_폼으로_돌아온다() {
        expect(BACKEND + "/faq000000001", HttpMethod.PATCH).andRespond(badRequest());
        expectList(SHIPPING, REFUND);

        assertThat(body(post("/faqs/faq000000001").param("question", " ").param("answer", "고친 답변").exchange()))
                .contains("저장하지 못함", "action=\"/faqs/faq000000001\"", "고친 답변</textarea>")
                .doesNotContain("바로 바뀌어요.</textarea>")
                .containsPattern("<tr class=\"is-selected\">\\s*<td><a href=\"/faqs\\?id=faq000000001\"");
    }

    /** 파서는 textarea 바로 뒤 줄바꿈 하나를 버린다. 보호용 줄바꿈을 늘 앞에 두어 값의 첫 줄바꿈을 지킨다. */
    @Test
    void 줄바꿈으로_시작하는_답변은_다시_그린_폼에서도_첫_줄바꿈이_남는다() {
        expect(BACKEND + "/faq000000001", HttpMethod.PATCH).andRespond(badRequest());
        expectList(SHIPPING);

        assertThat(body(post("/faqs/faq000000001").param("question", "q").param("answer", "\nx").exchange()))
                .contains("maxlength=\"500\" required>\n\nx</textarea>", "maxlength=\"50\" required>\nq</textarea>");
    }

    @Test
    void 줄바꿈으로_시작하는_기존_FAQ는_수정_폼에서_첫_줄바꿈이_남는다() {
        expectList(faq("faq000000005", "q", "\\nx", true, "2026-12-05T06:00:00Z"));

        assertThat(body(get("/faqs?id=faq000000005")))
                .contains("maxlength=\"500\" required>\n\nx</textarea>", "maxlength=\"50\" required>\nq</textarea>");
    }

    @Test
    void 처음_화면에는_입력_오류_안내가_없다() {
        expectList(SHIPPING);

        assertThat(body(get("/faqs"))).doesNotContain("저장하지 못함", "role=\"alert\"");
    }

    @Test
    void 없는_FAQ는_404다() {
        expectList(SHIPPING);
        expect(BACKEND + "/nobody000000", HttpMethod.PATCH).andRespond(faqNotFound());
        expect(BACKEND + "/nobody000000/visibility", HttpMethod.PATCH).andRespond(faqNotFound());

        assertThat(get("/faqs?id=nobody000000")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(post("/faqs/nobody000000").param("question", "q").param("answer", "a"))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(post("/faqs/nobody000000/visibility").param("visible", "false")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(strings = {"counts", "faq00000001", "faq0000000001", "a+b", "a?b", "a,operator=m",
            "ＡＢＣＤＥＦ１２３４５６", ""})
    void FAQ_ID_형식이_아니면_backend를_부르지_않고_404다(String id, CapturedOutput output) {
        assertThat(mvc.get().uri("/faqs").param("id", id).with(operator())).hasStatus(HttpStatus.NOT_FOUND);
        if (!id.isEmpty()) {
            assertThat(mvc.post().uri("/faqs/{id}", id).param("question", "q").param("answer", "a")
                    .with(operator()).with(csrf())).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(mvc.post().uri("/faqs/{id}/visibility", id).param("visible", "true")
                    .with(operator()).with(csrf())).hasStatus(HttpStatus.NOT_FOUND);
        }
        assertThat(output).doesNotContain("FAQ 수정 요청", "FAQ 노출 변경 요청");
    }

    @ParameterizedTest
    @CsvSource({
            "302, ''",
            "404, ''",
            "404, '{\"status\":404,\"code\":\"NOT_FOUND\"}'",
            "401, '{\"status\":401,\"code\":\"UNAUTHORIZED\"}'",
            "400, '{\"status\":400,\"code\":\"BAD_REQUEST\"}'",
            "406, '{\"status\":406,\"code\":\"NOT_ACCEPTABLE\"}'",
            "500, '{\"status\":500,\"code\":\"INTERNAL_SERVER_ERROR\"}'"
    })
    void 목록_backend_오류는_502다(int status, String problem, CapturedOutput output) {
        expect(BACKEND, HttpMethod.GET).andRespond(withStatus(HttpStatus.valueOf(status))
                .contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem));

        assertThat(get("/faqs")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(output).contains("백엔드 FAQ API 호출 실패: " + status).doesNotContain(KEY);
    }

    @Test
    void 노출_전환을_backend가_400으로_거절하면_502다() {
        expect(BACKEND + "/faq000000001/visibility", HttpMethod.PATCH).andRespond(badRequest());

        assertThat(post("/faqs/faq000000001/visibility").param("visible", "true")).hasStatus(HttpStatus.BAD_GATEWAY);
    }

    @Test
    void 쓰기가_실패하면_다시_보내지_않고_요청한_운영자가_남는다(CapturedOutput output) {
        expect(BACKEND, HttpMethod.POST).andRespond(withException(new SocketTimeoutException("Read timed out")));
        expect(BACKEND + "/faq000000001", HttpMethod.PATCH).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThat(post("/faqs").param("question", "비밀 질문").param("answer", "a")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(post("/faqs/faq000000001").param("question", "q").param("answer", "a"))
                .hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(output).contains("FAQ 등록 요청: operator=octocat",
                        "백엔드 FAQ API 호출 실패: java.net.SocketTimeoutException, operator=octocat",
                        "백엔드 FAQ API 호출 실패: 500 INTERNAL_SERVER_ERROR, faqId=faq000000001, operator=octocat")
                .doesNotContain("FAQ 등록:", "FAQ 수정:", "비밀 질문", KEY);
    }

    @Test
    void 연결_실패와_해석할_수_없는_응답은_502다(CapturedOutput output) {
        expect(BACKEND, HttpMethod.GET).andRespond(withException(new IOException("connection refused")));
        expect(BACKEND, HttpMethod.GET).andRespond(withSuccess("[{\"id\":\"secret\",", MediaType.APPLICATION_JSON));
        expect(BACKEND, HttpMethod.GET).andRespond(withSuccess("", MediaType.APPLICATION_JSON));
        expect(BACKEND, HttpMethod.GET).andRespond(withSuccess("[null]", MediaType.APPLICATION_JSON));
        expect(BACKEND, HttpMethod.GET).andRespond(withSuccess("[" + SHIPPING.replace("true", "null") + "]",
                MediaType.APPLICATION_JSON));
        expect(BACKEND, HttpMethod.GET).andRespond(withSuccess("[" + SHIPPING.replace("\"송금은 언제 확인되나요?\"", "null")
                + "]", MediaType.APPLICATION_JSON));

        for (int i = 0; i < 6; i++) {
            assertThat(get("/faqs")).hasStatus(HttpStatus.BAD_GATEWAY);
        }
        assertThat(output).contains("백엔드 FAQ API 호출 실패: java.io.IOException", "백엔드 FAQ API 호출 실패: 빈 응답",
                "백엔드 FAQ API 호출 실패: 빈 항목", "백엔드 FAQ API 호출 실패: java.lang.NullPointerException")
                .doesNotContain("secret");
    }

    @Test
    void 로그인하지_않으면_FAQ_화면과_쓰기에_들어오지_못한다() {
        assertThat(mvc.get().uri("/faqs").accept(MediaType.TEXT_HTML))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().endsWith("/login");
        assertThat(mvc.post().uri("/faqs").param("question", "q").param("answer", "a").with(csrf())
                .accept(MediaType.TEXT_HTML))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().endsWith("/login");
        assertThat(mvc.post().uri("/faqs/faq000000001").param("question", "q").param("answer", "a").with(csrf())
                .accept(MediaType.TEXT_HTML))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().endsWith("/login");
        assertThat(mvc.post().uri("/faqs/faq000000001/visibility").param("visible", "false").with(csrf())
                .accept(MediaType.TEXT_HTML))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().endsWith("/login");
    }

    @Test
    void 쓰기는_폼_토큰_없이_받지_않는다() {
        assertThat(mvc.post().uri("/faqs").param("question", "q").param("answer", "a").with(operator()))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.post().uri("/faqs/faq000000001").param("question", "q").param("answer", "a")
                .with(operator())).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.post().uri("/faqs/faq000000001/visibility").param("visible", "false").with(operator()))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void 폼에는_폼_토큰이_들어간다() {
        expectList(SHIPPING);

        assertThat(body(get("/faqs?id=faq000000001"))).containsPattern("name=\"_csrf\" value=\"[^\"]+\"");
    }

    private void expectList(String... items) {
        expect(BACKEND, HttpMethod.GET)
                .andRespond(withSuccess("[" + String.join(",", items) + "]", MediaType.APPLICATION_JSON));
    }

    private ResponseActions expect(String url, HttpMethod httpMethod) {
        return backend.expect(requestTo(url)).andExpect(method(httpMethod))
                .andExpect(header(BackendClientConfig.SECRET_KEY_HEADER, KEY));
    }

    private static ResponseCreator badRequest() {
        return withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_PROBLEM_JSON).body("""
                {"type":"about:blank","title":"Bad Request","status":400,"detail":"잘못된 요청입니다.",\
                "instance":"/v1/admin/faqs","code":"BAD_REQUEST"}""");
    }

    private static ResponseCreator faqNotFound() {
        return withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_PROBLEM_JSON).body("""
                {"type":"about:blank","title":"Not Found","status":404,"detail":"FAQ를 찾을 수 없습니다.",\
                "instance":"/v1/admin/faqs/x","code":"FAQ_NOT_FOUND"}""");
    }

    private static String faq(String id, String question, String answer, boolean visible, String updatedAt) {
        return """
                {"id":"%s","question":"%s","answer":"%s","displayOrder":0,"visible":%b,"updatedAt":"%s"}"""
                .formatted(id, question, answer, visible, updatedAt);
    }

    private MvcTestResult get(String uri) {
        return mvc.get().uri(uri).with(operator()).exchange();
    }

    private MockMvcRequestBuilder post(String uri) {
        return mvc.post().uri(uri).with(operator()).with(csrf());
    }

    private static String body(MvcTestResult result) {
        assertThat(result).hasStatusOk();
        try {
            return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RequestPostProcessor operator() {
        return oauth2Login().attributes(attributes -> attributes.put("login", "octocat"));
    }
}
