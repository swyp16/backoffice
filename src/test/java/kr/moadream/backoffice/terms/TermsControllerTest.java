package kr.moadream.backoffice.terms;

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

import java.io.UnsupportedEncodingException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import kr.moadream.backoffice.common.BackendClientConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class TermsControllerTest {

    private static final String KEY = "test-key";
    private static final String BACKEND = "http://backend.test/v1/admin/terms";
    private static final String V2 = row("tErMs0000002", 2, "2026-12-20", true, "2026-12-11T01:00:00Z");
    private static final String V1 = row("tErMs0000001", 1, "2026-12-01", false, "2026-11-30T15:30:00.123456Z");
    /** 줄바꿈(LF, CRLF), 탭, 태그, 따옴표가 섞인 원문. JSON 문자열로 쓴 값이다. */
    private static final String CONTENT_JSON = "제1조 목적\\n<script>alert(1)</script>\\r\\n\\t\\\"따옴표\\\" & 끝";
    private static final String CONTENT = "제1조 목적\n<script>alert(1)</script>\r\n\t\"따옴표\" & 끝";
    private static final String ALREADY = "이미 처리된 요청일 수 있음. 목록에서 새 버전이 등록됐는지 확인해 주세요.";
    private static final Pattern TOKEN = Pattern.compile(
            "<input type=\"hidden\" name=\"token\" value=\"([0-9a-f]{8}-[0-9a-f-]{27})\">");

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
    void 왼쪽_메뉴에서_약관_관리가_선택된다() {
        expectList("TERMS_OF_SERVICE", 0, page(0, 0));

        assertThat(get("/terms")).hasStatusOk().bodyText()
                .containsPattern("class=\"menu-item is-active\"\\s+aria-current=\"page\" href=\"/terms\">약관 관리")
                .containsPattern("href=\"/faqs\">FAQ 관리</a>\\s*<a class=\"menu-item[^>]*>약관 관리");
    }

    @Test
    void 기본은_이용약관이고_backend_순서대로_버전을_보여준다() {
        expectList("TERMS_OF_SERVICE", 0, page(0, 2, V2, V1));

        String body = body(get("/terms"));
        assertThat(body.indexOf("버전 2")).isLessThan(body.indexOf("버전 1"));
        assertThat(body)
                .containsPattern("<a class=\"chip is-active\" aria-current=\"true\" href=\"/terms\\?type=TERMS_OF_SERVICE\">"
                        + "이용약관</a>")
                .containsPattern("<a class=\"chip\" href=\"/terms\\?type=PRIVACY_CONSENT\">개인정보 수집·이용 동의</a>")
                .containsPattern("<a class=\"chip\" href=\"/terms\\?type=PRIVACY_POLICY\">개인정보처리방침</a>")
                .contains("href=\"/terms/tErMs0000002\"", "2026.12.20", "2026.12.11 10:00", "2026.12.01 00:30")
                .contains("<span class=\"badge is-soft\">지금 버전</span>", "<span class=\"badge is-muted\">지난 버전</span>")
                .contains("2개 버전 · 최근 버전 먼저", "href=\"/terms/new?type=TERMS_OF_SERVICE\"")
                .doesNotContain("class=\"alert\"", "class=\"pagination\"");
    }

    @Test
    void 종류와_페이지를_backend_쿼리로_바꾸고_페이지를_나눈다() {
        expectList("PRIVACY_CONSENT", 1, page(1, 23, V1));

        assertThat(body(get("/terms?type=PRIVACY_CONSENT&page=2")))
                .containsPattern("<a class=\"chip is-active\" aria-current=\"true\" href=\"/terms\\?type=PRIVACY_CONSENT\">")
                .contains("23개 버전", "<a href=\"/terms?type=PRIVACY_CONSENT&amp;page=1\">이전</a>")
                .containsPattern("<a href=\"/terms\\?type=PRIVACY_CONSENT&amp;page=2\"\\s+"
                        + "aria-current=\"page\" class=\"is-active\">2</a>");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1"})
    void 화면_page가_1보다_작으면_첫_페이지를_부른다(String screenPage) {
        expectList("TERMS_OF_SERVICE", 0, page(0, 1, V2));

        assertThat(body(get("/terms?page=" + screenPage))).contains("버전 2");
    }

    @Test
    void 없는_페이지는_빈_목록과_마지막_페이지로_가는_링크를_보여준다() {
        expectList("TERMS_OF_SERVICE", 4, page(4, 23));

        assertThat(body(get("/terms?page=5"))).contains("버전 없음", "23개 버전",
                "<a href=\"/terms?type=TERMS_OF_SERVICE&amp;page=2\">이전</a>").doesNotContain("class=\"alert\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"TERMS_OF_SERVICE", "PRIVACY_CONSENT"})
    void 필수_약관이_하나도_없으면_가입이_안_된다고_알린다(String type) {
        expectList(type, 0, page(0, 0));

        assertThat(body(get("/terms?type=" + type)))
                .contains("버전 없음", "0개 버전", "<p class=\"alert\">등록 전에는 회원 가입이 되지 않음</p>");
    }

    @Test
    void 개인정보처리방침은_비어_있어도_가입_안내가_없다() {
        expectList("PRIVACY_POLICY", 0, page(0, 0));

        assertThat(body(get("/terms?type=PRIVACY_POLICY"))).contains("버전 없음").doesNotContain("class=\"alert\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"terms_of_service", "MARKETING", "0", "TERMS_OF_SERVICE,PRIVACY_POLICY"})
    void 허용하지_않은_종류는_backend를_부르지_않고_400이다(String type) {
        assertThat(mvc.get().uri("/terms").param("type", type).with(operator())).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mvc.get().uri("/terms/new").param("type", type).with(operator()))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mvc.post().uri("/terms").param("type", type).param("content", CONTENT)
                .param("effectiveDate", "2026-12-20").param("confirm", "true").with(operator()).with(csrf()))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void 상세는_원문을_escape하고_줄바꿈을_보이는_클래스에_넣는다() {
        expectDetail("tErMs0000002").andRespond(withSuccess(detail("tErMs0000002", "PRIVACY_CONSENT", 2, CONTENT_JSON,
                true), MediaType.APPLICATION_JSON));

        String body = body(get("/terms/tErMs0000002"));
        assertThat(body)
                .contains("<div class=\"long-text\">" + HtmlUtils.htmlEscape(CONTENT) + "</div>")
                .contains("&lt;script&gt;", "\r\n\t&quot;따옴표&quot; &amp; 끝")
                .doesNotContain("<script>")
                .containsPattern("개인정보 수집·이용 동의 버전 2</span>\\s*<span class=\"badge is-soft\">지금 버전</span>")
                .containsPattern(item("시행일", "2026.12.20"))
                .containsPattern(item("등록 시각", "2026.12.11 10:00"))
                .contains("href=\"/terms?type=PRIVACY_CONSENT\"");
    }

    @Test
    void 지난_버전의_상세는_지난_버전으로_보인다() {
        expectDetail("tErMs0000001").andRespond(withSuccess(detail("tErMs0000001", "TERMS_OF_SERVICE", 1, "원문",
                false), MediaType.APPLICATION_JSON));

        assertThat(body(get("/terms/tErMs0000001"))).contains("<span class=\"badge is-muted\">지난 버전</span>");
    }

    @Test
    void 없는_약관은_404다() {
        expectDetail("nobody000000").andRespond(withStatus(HttpStatus.NOT_FOUND)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON).body("""
                        {"status":404,"code":"TERMS_NOT_FOUND"}"""));

        assertThat(get("/terms/nobody000000")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(strings = {"a+b", "a?b", "AbCdEf12345", "AbCdEf1234567", "ＡＢＣＤＥＦ１２３４５６", "counts"})
    void 약관_ID_형식이_아니면_backend를_부르지_않고_404다(String id) {
        assertThat(mvc.get().uri("/terms/{id}", id).with(operator())).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void 새_버전_등록_폼에는_되돌릴_수_없다는_안내와_확인_체크가_있다() {
        assertThat(body(get("/terms/new?type=PRIVACY_POLICY")))
                .contains("개인정보처리방침 새 버전 등록", "바로 지금 버전으로 공개", "되돌리기는 없다")
                .contains("<input type=\"hidden\" name=\"type\" value=\"PRIVACY_POLICY\">")
                .containsPattern("<textarea id=\"content\" name=\"content\" rows=\"20\" maxlength=\"50000\" required\\s*>"
                        + "\n</textarea>")
                .doesNotContain("null")
                .contains("<input type=\"date\" id=\"effectiveDate\" name=\"effectiveDate\" value=\"\" required>")
                .contains("<input type=\"checkbox\" name=\"confirm\" value=\"true\" required>")
                .contains("<button type=\"submit\" class=\"button is-danger\">새 버전 등록</button>")
                .doesNotContain("class=\"alert\"");
    }

    @Test
    void 등록은_CRLF만_LF로_바꾼_원문을_backend에_한_번_보내고_목록으로_돌아간다(CapturedOutput output) {
        expect(BACKEND, HttpMethod.POST)
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"type":"PRIVACY_CONSENT","content":"%s","effectiveDate":"2026-12-20"}"""
                        .formatted("제1조 목적\\n<script>alert(1)</script>\\n\\t\\\"따옴표\\\" & 끝\\r홀로 \\n\\n "),
                        JsonCompareMode.STRICT))
                .andRespond(request -> {
                    assertThat(serviceLog(output)).contains("약관 등록 요청: type=PRIVACY_CONSENT, operator=octocat")
                            .doesNotContain("약관 등록: ");
                    return withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
                            .body(registered()).createResponse(request);
                });

        assertThat(register("PRIVACY_CONSENT", CONTENT + "\r홀로 \r\n\n ", "2026-12-20", "true"))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().isEqualTo("/terms?type=PRIVACY_CONSENT");
        assertThat(serviceLog(output)).contains("약관 등록: type=PRIVACY_CONSENT, operator=octocat, id=tErMs0000003, version=3")
                .doesNotContain("제1조", KEY);
    }

    @Test
    void 확인_체크_없이_보낸_등록은_backend를_부르지_않고_입력을_유지한_폼으로_돌아간다() {
        Form form = open("TERMS_OF_SERVICE");
        assertForm(post(form, form.token(), "TERMS_OF_SERVICE", CONTENT, "2026-12-20", null),
                HttpStatus.BAD_REQUEST, "되돌릴 수 없음을 확인해 주세요.", CONTENT, "2026-12-20");
        assertForm(register("TERMS_OF_SERVICE", CONTENT, "2026-12-20", "false"),
                HttpStatus.BAD_REQUEST, "되돌릴 수 없음을 확인해 주세요.", CONTENT, "2026-12-20");
    }

    @Test
    void backend가_400으로_거절하면_입력을_유지한_폼으로_안내한다(CapturedOutput output) {
        String tooLong = "가\n".repeat(25_000) + "끝";
        expect(BACKEND, HttpMethod.POST).andExpect(jsonPath("$.content").value(tooLong))
                .andExpect(jsonPath("$.effectiveDate").value("2026-13-01"))
                .andRespond(problem(HttpStatus.BAD_REQUEST, "BAD_REQUEST"));

        assertForm(register("TERMS_OF_SERVICE", tooLong, "2026-13-01", "true"), HttpStatus.BAD_REQUEST,
                "등록하지 못함. 원문(공백만은 안 됨, 50,000자까지, 줄바꿈·탭 밖의 제어문자 불가)과 시행일을 확인해 주세요.",
                tooLong, "2026-13-01");
        assertThat(serviceLog(output)).contains("약관 등록 거절: 400 BAD_REQUEST, type=TERMS_OF_SERVICE, operator=octocat")
                .doesNotContain("가\n가", "약관 등록: ");
    }

    @Test
    void 다른_등록과_겹치면_409로_입력을_유지한_폼으로_안내한다() {
        expect(BACKEND, HttpMethod.POST).andRespond(problem(HttpStatus.CONFLICT, "TERMS_CONFLICT"));

        assertForm(register("PRIVACY_POLICY", CONTENT, "2026-12-20", "true"), HttpStatus.CONFLICT,
                "다른 등록과 겹쳐 등록하지 못함. 지금 버전을 확인하고 다시 등록해 주세요.", CONTENT, "2026-12-20");
    }

    @Test
    void 화면에서_줄바꿈_포함_50000자인_원문이_backend에도_50000자로_가고_폼으로도_그대로_돌아온다() {
        String screen = ("제1조 ①\t<b>&\"'가나다" + "\n").repeat(3_125);
        assertThat(screen).hasSize(50_000);
        String submitted = screen.replace("\n", "\r\n");
        expect(BACKEND, HttpMethod.POST).andExpect(jsonPath("$.content").value(screen))
                .andRespond(problem(HttpStatus.CONFLICT, "TERMS_CONFLICT"));

        assertForm(register("TERMS_OF_SERVICE", submitted, "2026-12-20", "true"), HttpStatus.CONFLICT,
                "다른 등록과 겹쳐", submitted, "2026-12-20");
    }

    @Test
    void 줄바꿈으로_시작하는_원문도_다시_그린_폼에서_첫_줄바꿈을_잃지_않는다() {
        expect(BACKEND, HttpMethod.POST).andExpect(jsonPath("$.content").value("\n제1조"))
                .andRespond(problem(HttpStatus.CONFLICT, "TERMS_CONFLICT"));

        MvcTestResult result = register("TERMS_OF_SERVICE", "\n제1조", "2026-12-20", "true");
        assertForm(result, HttpStatus.CONFLICT, "다른 등록과 겹쳐", "\n제1조", "2026-12-20");
        assertThat(text(result)).containsPattern("maxlength=\"50000\" required\\s*>\n\n제1조</textarea>");
    }

    @Test
    void 같은_폼을_두_번_보내면_backend에는_한_번만_가고_두_번째는_입력을_유지한_폼으로_안내한다() {
        expect(BACKEND, HttpMethod.POST).andRespond(withStatus(HttpStatus.CREATED)
                .contentType(MediaType.APPLICATION_JSON).body(registered()));
        Form form = open("TERMS_OF_SERVICE");

        assertThat(post(form, form.token(), "TERMS_OF_SERVICE", CONTENT, "2026-12-20", "true"))
                .hasStatus(HttpStatus.FOUND);
        assertForm(post(form, form.token(), "TERMS_OF_SERVICE", CONTENT, "2026-12-20", "true"),
                HttpStatus.CONFLICT, ALREADY, CONTENT, "2026-12-20");
    }

    @Test
    void 폼_토큰이_없거나_틀리면_backend를_부르지_않는다() {
        Form form = open("TERMS_OF_SERVICE");

        assertForm(post(form, null, "TERMS_OF_SERVICE", CONTENT, "2026-12-20", "true"),
                HttpStatus.CONFLICT, ALREADY, CONTENT, "2026-12-20");
        assertForm(post(form, "00000000-0000-0000-0000-000000000000", "TERMS_OF_SERVICE", CONTENT, "2026-12-20",
                "true"), HttpStatus.CONFLICT, ALREADY, CONTENT, "2026-12-20");
        assertForm(post(new Form(new MockHttpSession(), form.token()), form.token(), "TERMS_OF_SERVICE", CONTENT,
                "2026-12-20", "true"), HttpStatus.CONFLICT, ALREADY, CONTENT, "2026-12-20");
    }

    @Test
    void 폼을_새로_열면_앞서_연_폼의_토큰은_쓸_수_없다() {
        Form first = open("TERMS_OF_SERVICE");
        open(first.session(), "PRIVACY_POLICY");

        assertForm(post(first, first.token(), "TERMS_OF_SERVICE", CONTENT, "2026-12-20", "true"),
                HttpStatus.CONFLICT, ALREADY, CONTENT, "2026-12-20");
    }

    @Test
    void backend_오류_뒤_같은_폼을_다시_보내도_backend를_부르지_않는다() {
        expect(BACKEND, HttpMethod.POST).andRespond(withException(new SocketTimeoutException("Read timed out")));
        Form form = open("TERMS_OF_SERVICE");

        assertThat(post(form, form.token(), "TERMS_OF_SERVICE", CONTENT, "2026-12-20", "true"))
                .hasStatus(HttpStatus.BAD_GATEWAY);
        assertForm(post(form, form.token(), "TERMS_OF_SERVICE", CONTENT, "2026-12-20", "true"),
                HttpStatus.CONFLICT, ALREADY, CONTENT, "2026-12-20");
    }

    @Test
    void 다시_그린_폼의_새_토큰으로는_다시_등록할_수_있다() {
        expect(BACKEND, HttpMethod.POST).andRespond(problem(HttpStatus.BAD_REQUEST, "BAD_REQUEST"));
        expect(BACKEND, HttpMethod.POST).andRespond(problem(HttpStatus.CONFLICT, "TERMS_CONFLICT"));
        expect(BACKEND, HttpMethod.POST).andRespond(withStatus(HttpStatus.CREATED)
                .contentType(MediaType.APPLICATION_JSON).body(registered()));
        Form form = open("TERMS_OF_SERVICE");

        String unconfirmed = text(post(form, form.token(), "TERMS_OF_SERVICE", CONTENT, "2026-12-20", null));
        String invalid = text(post(form, token(unconfirmed), "TERMS_OF_SERVICE", CONTENT, "2026-12-20", "true"));
        String conflict = text(post(form, token(invalid), "TERMS_OF_SERVICE", CONTENT, "2026-12-20", "true"));
        assertThat(invalid).contains("등록하지 못함");
        assertThat(conflict).contains("다른 등록과 겹쳐");
        assertThat(post(form, token(conflict), "TERMS_OF_SERVICE", CONTENT, "2026-12-20", "true"))
                .hasStatus(HttpStatus.FOUND);
    }

    @RepeatedTest(20)
    void 같은_토큰으로_동시에_보내도_하나만_backend에_간다() throws Exception {
        expect(BACKEND, HttpMethod.POST).andRespond(withStatus(HttpStatus.CREATED)
                .contentType(MediaType.APPLICATION_JSON).body(registered()));
        Form form = open("TERMS_OF_SERVICE");
        CyclicBarrier start = new CyclicBarrier(2);
        Callable<Integer> submit = () -> {
            start.await();
            return post(form, form.token(), "TERMS_OF_SERVICE", CONTENT, "2026-12-20", "true").getResponse()
                    .getStatus();
        };

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<Integer>> results = pool.invokeAll(List.of(submit, submit));
            assertThat(List.of(results.get(0).get(), results.get(1).get()))
                    .containsExactlyInAnyOrder(HttpStatus.FOUND.value(), HttpStatus.CONFLICT.value());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " "})
    @NullSource
    void 종류_없는_등록은_backend를_부르지_않고_400이다(String type) {
        Form form = open("TERMS_OF_SERVICE");

        assertThat(post(form, form.token(), type, CONTENT, "2026-12-20", "true")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @ParameterizedTest
    @CsvSource({
            "409, CONFLICT",
            "404, NOT_FOUND",
            "401, UNAUTHORIZED",
            "500, INTERNAL_SERVER_ERROR"
    })
    void 그_밖의_등록_오류는_다시_보내지_않고_502다(int status, String code, CapturedOutput output) {
        expect(BACKEND, HttpMethod.POST).andRespond(problem(HttpStatus.valueOf(status), code));

        assertThat(register("TERMS_OF_SERVICE", CONTENT, "2026-12-20", "true")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(serviceLog(output)).contains("백엔드 약관 API 호출 실패: " + status)
                .contains("type=TERMS_OF_SERVICE, operator=octocat")
                .doesNotContain("제1조", KEY, "약관 등록: ");
    }

    @Test
    void 결과를_모르는_등록_실패에도_요청한_운영자가_남는다(CapturedOutput output) {
        expect(BACKEND, HttpMethod.POST).andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThat(register("TERMS_OF_SERVICE", CONTENT, "2026-12-20", "true")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(serviceLog(output)).contains("약관 등록 요청: type=TERMS_OF_SERVICE, operator=octocat",
                        "백엔드 약관 API 호출 실패: java.net.SocketTimeoutException, type=TERMS_OF_SERVICE")
                .doesNotContain("약관 등록: ", "제1조");
    }

    @ParameterizedTest
    @CsvSource({
            "302, ''",
            "404, ''",
            "404, '{\"status\":404,\"code\":\"NOT_FOUND\"}'",
            "400, '{\"status\":400,\"code\":\"BAD_REQUEST\"}'",
            "500, '{\"status\":500,\"code\":\"INTERNAL_SERVER_ERROR\"}'"
    })
    void 목록과_상세의_backend_오류는_502다(int status, String problem, CapturedOutput output) {
        expectList("TERMS_OF_SERVICE", 0).andRespond(withStatus(HttpStatus.valueOf(status))
                .contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem));
        expectDetail("tErMs0000002").andRespond(withStatus(HttpStatus.valueOf(status))
                .contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem));

        assertThat(get("/terms")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(get("/terms/tErMs0000002")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(serviceLog(output)).contains("백엔드 약관 API 호출 실패: " + status).doesNotContain(KEY);
    }

    @Test
    void backend_응답이_비었거나_필수_값이_없으면_502다(CapturedOutput output) {
        expectList("TERMS_OF_SERVICE", 0).andRespond(withSuccess("", MediaType.APPLICATION_JSON));
        expectList("TERMS_OF_SERVICE", 0, page(0, 1, V2.replace("\"2026-12-11T01:00:00Z\"", "null")));
        expectDetail("tErMs0000002").andRespond(withSuccess(detail("tErMs0000002", "TERMS_OF_SERVICE", 2, "원문", true)
                .replace("\"원문\"", "null"), MediaType.APPLICATION_JSON));
        expectDetail("tErMs0000002").andRespond(withSuccess(detail("tErMs0000002", "MARKETING", 2, "비밀 원문", true),
                MediaType.APPLICATION_JSON));

        assertThat(get("/terms")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(get("/terms")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(get("/terms/tErMs0000002")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(get("/terms/tErMs0000002")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(serviceLog(output)).contains("백엔드 약관 API 호출 실패: 빈 응답").doesNotContain("비밀 원문");
    }

    @Test
    void 등록은_폼_토큰_없이_받지_않는다() {
        assertThat(mvc.post().uri("/terms").param("type", "TERMS_OF_SERVICE").param("content", CONTENT)
                .param("effectiveDate", "2026-12-20").param("confirm", "true").with(operator()))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void 로그인하지_않으면_약관_화면과_등록에_들어오지_못한다() {
        for (String uri : new String[] {"/terms", "/terms/tErMs0000002", "/terms/new"}) {
            assertThat(mvc.get().uri(uri).accept(MediaType.TEXT_HTML))
                    .hasStatus(HttpStatus.FOUND).redirectedUrl().endsWith("/login");
        }
        assertThat(mvc.post().uri("/terms").param("type", "TERMS_OF_SERVICE").param("content", CONTENT)
                .param("effectiveDate", "2026-12-20").param("confirm", "true").with(csrf())
                .accept(MediaType.TEXT_HTML))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().endsWith("/login");
    }

    /** 다른 로그(실패한 요청의 출력 등)와 섞이지 않게 약관 서비스의 로그 줄만 본다. */
    private static String serviceLog(CapturedOutput output) {
        return output.getAll().lines().filter(line -> line.contains("terms.TermsService"))
                .collect(Collectors.joining("\n"));
    }

    private void assertForm(MvcTestResult result, HttpStatus status, String notice, String content,
            String effectiveDate) {
        assertThat(result).hasStatus(status);
        assertThat(text(result))
                .containsPattern("<p class=\"alert\" role=\"alert\">" + Pattern.quote(notice))
                .containsPattern(TOKEN)
                .containsPattern("maxlength=\"50000\" required\\s*>\n" + Pattern.quote(HtmlUtils.htmlEscape(content))
                        + "</textarea>")
                .contains("name=\"effectiveDate\" value=\"" + effectiveDate + "\"")
                .contains("<input type=\"checkbox\" name=\"confirm\" value=\"true\" required>");
    }

    /** 등록 폼을 새 세션으로 열고 보낸다. */
    private MvcTestResult register(String type, String content, String effectiveDate, String confirm) {
        Form form = open(type);
        return post(form, form.token(), type, content, effectiveDate, confirm);
    }

    private record Form(MockHttpSession session, String token) {
    }

    private Form open(String type) {
        return open(new MockHttpSession(), type);
    }

    private Form open(MockHttpSession session, String type) {
        return new Form(session, token(body(mvc.get().uri("/terms/new").param("type", type).session(session)
                .with(operator()).exchange())));
    }

    private static String token(String html) {
        Matcher matcher = TOKEN.matcher(html);
        assertThat(matcher.find()).as("폼 토큰").isTrue();
        return matcher.group(1);
    }

    /** null인 값은 파라미터로 보내지 않는다. */
    private MvcTestResult post(Form form, String token, String type, String content, String effectiveDate,
            String confirm) {
        MockMvcTester.MockMvcRequestBuilder request = mvc.post().uri("/terms").session(form.session())
                .param("content", content).param("effectiveDate", effectiveDate).with(operator()).with(csrf());
        if (token != null) {
            request.param("token", token);
        }
        if (type != null) {
            request.param("type", type);
        }
        if (confirm != null) {
            request.param("confirm", confirm);
        }
        return request.exchange();
    }

    private void expectList(String type, int page, String response) {
        expectList(type, page).andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
    }

    private ResponseActions expectList(String type, int page) {
        return expect(BACKEND + "?type=" + type + "&page=" + page + "&size=20", HttpMethod.GET);
    }

    private ResponseActions expectDetail(String id) {
        return expect(BACKEND + "/" + id, HttpMethod.GET);
    }

    private ResponseActions expect(String url, HttpMethod httpMethod) {
        return backend.expect(requestTo(url)).andExpect(method(httpMethod))
                .andExpect(header(BackendClientConfig.SECRET_KEY_HEADER, KEY));
    }

    private static ResponseCreator problem(HttpStatus status, String code) {
        return withStatus(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body("""
                {"type":"about:blank","status":%d,"code":"%s"}""".formatted(status.value(), code));
    }

    private static String registered() {
        return """
                {"id":"tErMs0000003","type":"PRIVACY_CONSENT","version":3,"content":"%s","effectiveDate":"2026-12-20"}"""
                .formatted(CONTENT_JSON);
    }

    private static String row(String id, int version, String effectiveDate, boolean active, String createdAt) {
        return """
                {"id":"%s","type":"TERMS_OF_SERVICE","version":%d,"effectiveDate":"%s","active":%b,"createdAt":"%s"}"""
                .formatted(id, version, effectiveDate, active, createdAt);
    }

    private static String detail(String id, String type, int version, String contentJson, boolean active) {
        return """
                {"id":"%s","type":"%s","version":%d,"content":"%s","effectiveDate":"2026-12-20","active":%b,\
                "createdAt":"2026-12-11T01:00:00Z"}""".formatted(id, type, version, contentJson, active);
    }

    private static String item(String label, String value) {
        return "<dt>" + label + "</dt>\\s*<dd>" + Pattern.quote(value) + "</dd>";
    }

    private static String page(int page, long totalCount, String... items) {
        return """
                {"items":[%s],"page":%d,"size":20,"totalCount":%d,"hasNext":%b}"""
                .formatted(String.join(",", items), page, totalCount, page * 20L + items.length < totalCount);
    }

    private MvcTestResult get(String uri) {
        return mvc.get().uri(uri).with(operator()).exchange();
    }

    private static String body(MvcTestResult result) {
        assertThat(result).hasStatusOk();
        return text(result);
    }

    private static String text(MvcTestResult result) {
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
