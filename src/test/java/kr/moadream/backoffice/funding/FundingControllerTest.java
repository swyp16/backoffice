package kr.moadream.backoffice.funding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.UnsupportedEncodingException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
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
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.client.RestClient;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class FundingControllerTest {

    private static final String KEY = "test-key";
    private static final String BACKEND = "http://backend.test/v1/admin/fundings";
    private static final String JIYUN = funding("funding00001", "SURPRISE", "IN_PROGRESS", "지윤", "member000001",
            189000, "2026-12-24", "2026-12-03T02:00:00Z");
    private static final String WISH = funding("funding00002", "MY_WISH", "ACHIEVED", "김유나", "member000001",
            389000, "2026-12-10", "2026-12-01T15:30:00.123456Z");
    private static final String CANCELED = funding("funding00003", "SURPRISE", "CANCELED", "현우", "member000002",
            1234567, "2026-11-25", "2026-11-20T00:00:00Z");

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
    void 왼쪽_메뉴에서_펀딩_관리가_선택된다() {
        expectList("?page=0&size=20", page(0, 1, JIYUN));

        assertThat(get("/fundings")).hasStatusOk().bodyText()
                .containsPattern("class=\"menu-item is-active\"\\s+aria-current=\"page\" href=\"/fundings\">펀딩 관리")
                .doesNotContain("is-disabled");
    }

    @Test
    void 목록은_backend_순서대로_그리고_화면_값으로_바꿔_보여준다() {
        expectList("?page=0&size=20", page(0, 3, JIYUN, WISH, CANCELED));

        String body = body(get("/fundings"));
        assertThat(body.indexOf("funding00001")).isLessThan(body.indexOf("funding00002"));
        assertThat(body.indexOf("funding00002")).isLessThan(body.indexOf("funding00003"));
        assertThat(body).contains("3건 · 개설일 최신순", "친구 몰래", "내 위시", "189,000원", "1,234,567원",
                        "2026.12.24", "2026.12.03 11:00", "2026.12.02 00:30")
                .contains("href=\"/fundings/funding00001\"", "href=\"/members/member000001\"")
                .contains("<span class=\"badge is-soft\">진행 중</span>",
                        "<span class=\"badge is-muted\">목표 달성</span>", "<span class=\"badge is-muted\">취소</span>")
                .doesNotContain("펀딩 없음");
    }

    @Test
    void 검색_조건을_backend_쿼리로_바꾸고_링크에_유지한다() {
        expectList("?q=a%2Bb&status=FAILED&type=SURPRISE&ownerId=member000001&page=1&size=20", page(1, 45, JIYUN));

        String body = body(mvc.get().uri("/fundings").param("q", " a+b ").param("status", "FAILED")
                .param("type", "SURPRISE").param("ownerId", "member000001").param("page", "2")
                .with(operator()).exchange());
        assertThat(body).contains("45건",
                "href=\"/fundings?q=a%2Bb&amp;status=FAILED&amp;type=SURPRISE&amp;ownerId=member000001\"",
                "href=\"/fundings?q=a%2Bb&amp;status=FAILED&amp;type=SURPRISE&amp;ownerId=member000001&amp;page=3\"",
                "의 펀딩만 보는 중", "name=\"ownerId\" value=\"member000001\"");
    }

    @Test
    void 펀딩이_없으면_빈_목록이고_페이지_줄이_없다() {
        expectList("?page=0&size=20", page(0, 0));

        assertThat(body(get("/fundings"))).contains("펀딩 없음", "0건").doesNotContain("class=\"pagination\"",
                "의 펀딩만 보는 중");
    }

    @Test
    void 없는_페이지는_빈_목록과_마지막_페이지로_가는_링크를_보여준다() {
        expectList("?page=2&size=20", page(2, 5));

        assertThat(body(get("/fundings?page=3"))).contains("펀딩 없음", "5건", "<a href=\"/fundings\">이전</a>");
    }

    @ParameterizedTest
    @CsvSource({"q, 'a\tb'", "q, '\u0000'", "ownerId, short", "ownerId, 'member00000,'", "status, DONE",
            "type, surprise"})
    void 잘못된_검색_조건은_backend를_부르지_않고_400이다(String name, String value) {
        assertThat(mvc.get().uri("/fundings").param(name, value).with(operator()))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void 검색어가_100자를_넘으면_backend를_부르지_않고_400이다() {
        expectList("?q=" + "a".repeat(100) + "&page=0&size=20", page(0, 0));

        assertThat(mvc.get().uri("/fundings").param("q", "a".repeat(100)).with(operator())).hasStatusOk();
        assertThat(mvc.get().uri("/fundings").param("q", "a".repeat(101)).with(operator()))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void 상세에_펀딩_정보와_가려진_계좌와_상품을_보여준다() {
        expectDetail("funding00001").andRespond(withSuccess(detail(JIYUN, 2, "null", """
                [{"name":"무선 헤드폰","price":159000,"storeName":"모아스토어","url":"https://example.com/p?a=1&b=2"},
                 {"name":"<b>케이스</b>","price":30000,"storeName":null,"url":null}]"""),
                MediaType.APPLICATION_JSON));

        assertThat(body(get("/fundings/funding00001")))
                .contains("지윤에게 주는 펀딩", "<span class=\"badge is-soft\">진행 중</span>",
                        "href=\"/members/member000001\"", "무선 헤드폰", "159,000원", "모아스토어", "30,000원",
                        "https://example.com/p?a=1&amp;b=2", "&lt;b&gt;케이스&lt;/b&gt;")
                .containsPattern(detail("유형", "친구 몰래"))
                .containsPattern(detail("목표 금액", "189,000원"))
                .containsPattern(detail("마감일", "2026.12.24"))
                .containsPattern(detail("기간 연장", "2회"))
                .containsPattern(detail("개설 일시", "2026.12.03 11:00"))
                .containsPattern(detail("취소 일시", "-"))
                .containsPattern(detail("예금주", "김**"))
                .contains("******7890", "MOA006")
                .doesNotContain("<b>케이스</b>", "method=\"post\" action=\"/fundings");
    }

    @Test
    void 취소한_펀딩의_상세는_취소_일시를_보여준다() {
        expectDetail("funding00003").andRespond(withSuccess(detail(CANCELED, 0, "\"2026-11-22T03:10:00Z\"", "[]"),
                MediaType.APPLICATION_JSON));

        assertThat(body(get("/fundings/funding00003")))
                .contains("<span class=\"badge is-muted\">취소</span>", "상품 없음")
                .containsPattern(detail("취소 일시", "2026.11.22 12:10"));
    }

    @Test
    void 없는_펀딩은_404다() {
        expectDetail("nobody000000").andRespond(withStatus(HttpStatus.NOT_FOUND)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON).body("""
                        {"type":"about:blank","title":"Not Found","status":404,"detail":"펀딩을 찾을 수 없습니다.",\
                        "instance":"/v1/admin/fundings/x","code":"FUNDING_NOT_FOUND"}"""));

        assertThat(get("/fundings/nobody000000")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(strings = {"a+b", "a?b", "AbCdEf12345", "AbCdEf1234567", "ＡＢＣＤＥＦ１２３４５６"})
    void 펀딩_ID_형식이_아니면_backend를_부르지_않고_404다(String id) {
        assertThat(mvc.get().uri("/fundings/{id}", id).with(operator())).hasStatus(HttpStatus.NOT_FOUND);
    }

    @ParameterizedTest
    @CsvSource({
            "302, ''",
            "404, ''",
            "404, '{\"status\":404,\"code\":\"NOT_FOUND\"}'",
            "401, '{\"status\":401,\"code\":\"UNAUTHORIZED\"}'",
            "400, '{\"status\":400,\"code\":\"BAD_REQUEST\"}'",
            "500, '{\"status\":500,\"code\":\"INTERNAL_SERVER_ERROR\"}'"
    })
    void backend_오류는_502이고_로그에_검색어를_남기지_않는다(int status, String problem, CapturedOutput output) {
        expectList("?q=secret-word&page=0&size=20").andRespond(withStatus(HttpStatus.valueOf(status))
                .contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem));
        expectDetail("funding00001").andRespond(withStatus(HttpStatus.valueOf(status))
                .contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem));

        assertThat(get("/fundings?q=secret-word")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(get("/fundings/funding00001")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(output).contains("백엔드 펀딩 API 호출 실패: " + status).doesNotContain("secret-word", KEY);
    }

    @Test
    void 연결_실패와_해석할_수_없는_응답과_필수_값이_없는_응답은_502다(CapturedOutput output) {
        expectList("?page=0&size=20").andRespond(withException(new SocketTimeoutException("Read timed out")));
        expectList("?page=0&size=20", "<html>");
        expectList("?page=0&size=20", "{\"totalCount\":1}");
        expectList("?page=0&size=20", page(0, 1, JIYUN.replace("\"SURPRISE\"", "null")));
        expectDetail("funding00001").andRespond(withSuccess(JIYUN, MediaType.APPLICATION_JSON));

        for (int i = 0; i < 4; i++) {
            assertThat(get("/fundings")).hasStatus(HttpStatus.BAD_GATEWAY);
        }
        assertThat(get("/fundings/funding00001")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(output).contains("백엔드 펀딩 API 호출 실패: java.net.SocketTimeoutException");
    }

    @Test
    void 로그인하지_않으면_펀딩_화면에_들어오지_못한다() {
        assertThat(mvc.get().uri("/fundings")).hasStatus(HttpStatus.FOUND);
        assertThat(mvc.get().uri("/fundings/funding00001")).hasStatus(HttpStatus.FOUND);
    }

    private void expectList(String query, String response) {
        expectList(query).andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
    }

    private ResponseActions expectList(String query) {
        return expect(BACKEND + query);
    }

    private ResponseActions expectDetail(String id) {
        return expect(BACKEND + "/" + id);
    }

    private ResponseActions expect(String url) {
        return backend.expect(requestTo(url)).andExpect(method(HttpMethod.GET))
                .andExpect(header(BackendClientConfig.SECRET_KEY_HEADER, KEY));
    }

    private static String funding(String id, String type, String status, String recipientName, String ownerId,
            long goalAmount, String endDate, String openedAt) {
        return """
                {"id":"%s","type":"%s","status":"%s","recipientName":"%s","ownerId":"%s","goalAmount":%d,\
                "endDate":"%s","openedAt":"%s"}"""
                .formatted(id, type, status, recipientName, ownerId, goalAmount, endDate, openedAt);
    }

    /** 목록 항목에 상세 전용 필드를 붙인다. */
    private static String detail(String funding, int extensionCount, String canceledAt, String items) {
        return funding.substring(0, funding.length() - 1) + """
                ,"extensionCount":%d,"canceledAt":%s,"participationCode":"MOA006","bankCode":"004",\
                "maskedAccountNumber":"******7890","maskedHolderName":"김**","items":%s}"""
                .formatted(extensionCount, canceledAt, items);
    }

    private static String detail(String label, String value) {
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
