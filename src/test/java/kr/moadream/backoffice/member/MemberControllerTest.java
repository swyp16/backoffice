package kr.moadream.backoffice.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import kr.moadream.backoffice.common.BackendClientConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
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
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriUtils;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class MemberControllerTest {

    private static final String KEY = "test-key";
    private static final String BACKEND = "http://backend.test/v1/admin/members";
    private static final String YUNA = member("member000001", "KAKAO", "김유나", "\"yuna@kakao.com\"",
            "2026-12-01T00:01:00Z", "2026-12-01T00:05:00Z", "null");
    private static final String MINHO = member("member000002", "NAVER", "이민호", "\"minho@naver.com\"",
            "2026-12-01T00:02:00Z", "2026-12-01T00:02:00Z", "null");
    private static final String WITHDRAWN = member("member000003", "GOOGLE", "탈퇴한 사용자", "null",
            "2026-12-01T09:30:00.123456Z", "2026-12-01T09:31:00Z", "\"2026-12-03T02:00:00Z\"");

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
    void 왼쪽_메뉴에서_회원_관리가_선택된다() {
        expectSearch("?page=0&size=20", "", page(0, 3, MINHO, YUNA, WITHDRAWN), counts(2, 1));

        assertThat(get("/members")).hasStatusOk().bodyText()
                .containsPattern("class=\"menu-item is-active\"\\s+aria-current=\"page\" href=\"/members\">회원 관리");
    }

    @Test
    void 목록은_backend_순서대로_그리고_상태별_인원을_보여준다() {
        expectSearch("?page=0&size=20", "", page(0, 3, MINHO, YUNA, WITHDRAWN), counts(2, 1));

        String body = body(get("/members"));
        assertThat(body.indexOf("이민호")).isLessThan(body.indexOf("김유나"));
        assertThat(body.indexOf("김유나")).isLessThan(body.indexOf("탈퇴한 사용자"));
        assertThat(body).contains("전체 3", "활동 2", "탈퇴 1", "3명", "2026.12.01 09:01", "2026.12.01 18:30")
                .contains("<td>-</td>")
                .containsPattern("<span class=\"badge is-muted\">탈퇴</span>");
    }

    @Test
    void 검색_조건을_backend_쿼리로_바꾼다() {
        expectSearch("?q=a%2Bb&provider=KAKAO&status=ACTIVE&page=1&size=20", "?q=a%2Bb&provider=KAKAO",
                page(1, 21, YUNA), counts(21, 1));
        expectSearch("?q=%EC%9C%A0%EB%82%98&page=0&size=20", "?q=%EC%9C%A0%EB%82%98", page(0, 0), counts(0, 0));
        expectSearch("?page=0&size=20", "", page(0, 1, YUNA), counts(1, 0));

        assertThat(body(mvc.get().uri("/members").param("q", "a+b").param("provider", "KAKAO")
                .param("status", "ACTIVE").param("page", "2").with(operator()).exchange()))
                .contains("김유나", "전체 22", "활동 21", "탈퇴 1", "21명");
        assertThat(body(mvc.get().uri("/members").param("q", "유나").with(operator()).exchange())).contains("회원 없음");
        assertThat(body(mvc.get().uri("/members").param("q", "   ").with(operator()).exchange())).contains("김유나");
    }

    @Test
    void 검색어는_링크에서도_그대로_유지된다() {
        expectSearch("?q=a%2Bb&page=0&size=20", "?q=a%2Bb", page(0, 1, YUNA), counts(1, 0));

        assertThat(body(mvc.get().uri("/members").param("q", "a+b").with(operator()).exchange()))
                .contains("href=\"/members?q=a%2Bb&amp;status=ACTIVE\"");
    }

    @Test
    void 검색어가_100자를_넘으면_backend를_부르지_않고_400이다() {
        expectSearch("?q=" + "a".repeat(100) + "&page=0&size=20", "?q=" + "a".repeat(100), page(0, 0), counts(0, 0));

        assertThat(mvc.get().uri("/members").param("q", "a".repeat(100)).with(operator())).hasStatusOk();
        assertThat(mvc.get().uri("/members").param("q", "a".repeat(101)).with(operator()))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\tb", "a\rb", "a\nb", "a\u0000b", "a\u007Fb", "a\u0085b", "\tyuna", "yuna\n", "\t",
            "\u0000"})
    void 검색어에_제어문자가_있으면_backend를_부르지_않고_400이다(String q) {
        assertThat(mvc.get().uri("/members").param("q", q).with(operator())).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @ParameterizedTest
    @MethodSource("validQueries")
    void 공백과_이모지와_결합_문자는_검색어로_backend에_간다(String q, String expected) {
        String query = "?q=" + UriUtils.encode(expected, StandardCharsets.UTF_8);
        expectSearch(query + "&page=0&size=20", query, page(0, 0), counts(0, 0));

        assertThat(mvc.get().uri("/members").param("q", q).with(operator())).hasStatusOk();
    }

    /** 가운데 공백(반각, 전각, NBSP)과 ZWJ 이모지, 결합 문자는 그대로 두고 앞뒤 전각 공백은 떼고 길이를 센다. */
    static Stream<Arguments> validQueries() {
        String text = "김".repeat(100);
        String padding = "　".repeat(10);
        return Stream.of(
                Arguments.of("김 유나", "김 유나"),
                Arguments.of("김　유나", "김　유나"),
                Arguments.of("김 유나", "김 유나"),
                Arguments.of("👨‍👩‍👧", "👨‍👩‍👧"),
                Arguments.of("é", "é"),
                Arguments.of(padding + text + padding, text));
    }

    @Test
    void 검색_입력은_100자까지만_받는다() {
        expectSearch("?page=0&size=20", "", page(0, 0), counts(0, 0));

        assertThat(body(get("/members"))).containsPattern("<input type=\"search\" name=\"q\"[^>]* maxlength=\"100\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1"})
    void 화면_page가_1보다_작으면_첫_페이지를_부른다(String screenPage) {
        expectSearch("?page=0&size=20", "", page(0, 1, YUNA), counts(1, 0));

        assertThat(body(get("/members?page=" + screenPage))).contains("김유나");
    }

    @Test
    void 스무_명이_넘으면_페이지를_나눈다() {
        expectSearch("?page=0&size=20", "", page(0, 23, YUNA), counts(23, 0));

        assertThat(body(get("/members"))).contains("23명", "href=\"/members?page=2\"");
    }

    @Test
    void 회원이_없으면_한_페이지라_페이지_줄이_없다() {
        expectSearch("?page=0&size=20", "", page(0, 0), counts(0, 0));

        assertThat(body(get("/members"))).contains("회원 없음", "0명").doesNotContain("class=\"pagination\"");
    }

    @Test
    void 전체_건수가_int_범위를_넘어도_다음_페이지로_갈_수_있다() {
        expectSearch("?page=0&size=20", "", page(0, 50_000_000_000L, YUNA), counts(50_000_000_000L, 0));

        assertThat(body(get("/members"))).contains("50000000000명", "<a href=\"/members?page=2\">다음</a>");
    }

    @Test
    void 없는_페이지는_빈_목록과_마지막_페이지로_가는_링크를_보여준다() {
        expectSearch("?page=4&size=20", "", page(4, 23), counts(23, 0));
        expectSearch("?page=2&size=20", "", page(2, 5), counts(5, 0));

        assertThat(body(get("/members?page=5"))).contains("회원 없음", "23명", "<a href=\"/members?page=2\">이전</a>")
                .doesNotContain("page=5");
        assertThat(body(get("/members?page=3"))).contains("회원 없음", "5명", "<a href=\"/members\">이전</a>");
    }

    @Test
    void 목록은_가입일_최신순_고정이고_정렬을_고를_수_없다() {
        expectSearch("?page=0&size=20", "", page(0, 1, YUNA), counts(1, 0));

        assertThat(body(get("/members?sort=oldest"))).contains("가입일 최신순", "aria-sort=\"descending\"")
                .doesNotContain("name=\"sort\"", "오래된순", "sort=oldest");
    }

    @Test
    void 상세에_회원_정보와_펀딩_목업을_보여준다() {
        expectDetail("member000001").andRespond(withSuccess(YUNA, MediaType.APPLICATION_JSON));

        assertThat(body(get("/members/member000001")))
                .contains("김유나", "yuna@kakao.com", "카카오", "연 펀딩", "참여한 펀딩", "목업", "탈퇴 처리")
                .containsPattern(detail("가입 일시", "2026.12.01 09:01"))
                .containsPattern(detail("약관 동의 일시", "2026.12.01 09:05"))
                .containsPattern(detail("탈퇴 일시", "-"))
                .contains("action=\"/members/member000001/withdraw\"")
                .containsPattern("<input type=\"checkbox\" name=\"confirm\" value=\"true\" required>");
    }

    @Test
    void 탈퇴한_회원의_상세에는_탈퇴_처리_폼이_없다() {
        expectDetail("member000003").andRespond(withSuccess(WITHDRAWN, MediaType.APPLICATION_JSON));

        assertThat(body(get("/members/member000003")))
                .contains("탈퇴한 회원")
                .containsPattern(detail("이메일", "-"))
                .containsPattern(detail("가입 일시", "2026.12.01 18:30"))
                .containsPattern(detail("약관 동의 일시", "2026.12.01 18:31"))
                .containsPattern(detail("탈퇴 일시", "2026.12.03 11:00"))
                .doesNotContain("되돌릴 수 없음", "/withdraw");
    }

    @Test
    void 없는_회원은_404다() {
        expectDetail("nobody000000").andRespond(memberNotFound());
        backend.expect(requestTo(BACKEND + "/nobody000000/withdraw")).andExpect(method(HttpMethod.POST))
                .andExpect(header(BackendClientConfig.SECRET_KEY_HEADER, KEY))
                .andRespond(memberNotFound());

        assertThat(get("/members/nobody000000")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.post().uri("/members/nobody000000/withdraw").param("confirm", "true")
                .with(operator()).with(csrf()))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(strings = {"counts", "nfREAL01, operator=mallory", "a+b", "a?b", "AbCdEf12345", "AbCdEf1234567",
            "a,operator=m", "ＡＢＣＤＥＦ１２３４５６"})
    void 회원_ID_형식이_아니면_backend를_부르지_않고_404다(String id, CapturedOutput output) {
        assertThat(mvc.get().uri("/members/{id}", id).with(operator())).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.post().uri("/members/{id}/withdraw", id).param("confirm", "true")
                .with(operator()).with(csrf()))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.post().uri("/members/{id}/withdraw", id).with(operator()).with(csrf()))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.post().uri("/members/{id}/withdraw", id).param("confirm", "false")
                .with(operator()).with(csrf()))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(output).doesNotContain("회원 탈퇴 요청", "mallory");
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
        expectList("?q=yuna%40kakao.com&page=0&size=20").andRespond(withStatus(HttpStatus.valueOf(status))
                .contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem));

        assertThat(mvc.get().uri("/members").param("q", "yuna@kakao.com").with(operator()))
                .hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(output).contains("백엔드 회원 API 호출 실패: " + status).doesNotContain("yuna@kakao.com", KEY);
    }

    @Test
    void 상태별_건수_호출이_실패해도_502다(CapturedOutput output) {
        expectList("?q=yuna%40kakao.com&page=0&size=20", page(0, 1, YUNA));
        expectCounts("?q=yuna%40kakao.com").andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThat(mvc.get().uri("/members").param("q", "yuna@kakao.com").with(operator()))
                .hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(output).contains("백엔드 회원 API 호출 실패: 500").doesNotContain("yuna@kakao.com", KEY);
    }

    @Test
    void 연결_실패와_해석할_수_없는_응답은_502다(CapturedOutput output) {
        expectDetail("member000001").andRespond(withException(new IOException("connection refused")));
        expectDetail("member000001").andRespond(withSuccess("{\"id\":\"secret@kakao.com\",", MediaType.APPLICATION_JSON));

        assertThat(get("/members/member000001")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(get("/members/member000001")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(output).contains("백엔드 회원 API 호출 실패: java.io.IOException")
                .doesNotContain("secret@kakao.com");
    }

    @Test
    void backend가_빈_본문을_주면_502다(CapturedOutput output) {
        expectDetail("member000001").andRespond(withSuccess("", MediaType.APPLICATION_JSON));
        expectList("?page=0&size=20").andRespond(withSuccess("", MediaType.APPLICATION_JSON));

        assertThat(get("/members/member000001")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(get("/members")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(output).contains("백엔드 회원 API 호출 실패: 빈 응답");
    }

    @Test
    void backend_응답에_필수_값이_없으면_502다(CapturedOutput output) {
        expectList("?page=0&size=20").andRespond(withSuccess(
                "{\"items\":null,\"page\":0,\"size\":20,\"totalCount\":1,\"hasNext\":false}",
                MediaType.APPLICATION_JSON));
        expectList("?page=0&size=20", page(0, 1, "null"));
        expectDetail("member000001").andRespond(withSuccess(YUNA.replace("\"KAKAO\"", "null"),
                MediaType.APPLICATION_JSON));
        expectDetail("member000001").andRespond(withSuccess(YUNA.replace("\"2026-12-01T00:01:00Z\"", "null"),
                MediaType.APPLICATION_JSON));
        expectDetail("member000001").andRespond(withSuccess(YUNA.replace("\"member000001\"", "null"),
                MediaType.APPLICATION_JSON));
        expectDetail("member000001").andRespond(withSuccess(YUNA.replace("\"김유나\"", "null"),
                MediaType.APPLICATION_JSON));
        expectDetail("member000001").andRespond(withSuccess(YUNA.replace("\"2026-12-01T00:05:00Z\"", "null"),
                MediaType.APPLICATION_JSON));

        assertThat(get("/members")).hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(get("/members")).hasStatus(HttpStatus.BAD_GATEWAY);
        for (int i = 0; i < 5; i++) {
            assertThat(get("/members/member000001")).hasStatus(HttpStatus.BAD_GATEWAY);
        }
        assertThat(output).contains("백엔드 회원 API 호출 실패: java.lang.NullPointerException");
    }

    @Test
    void 로그인하지_않으면_회원_화면과_탈퇴_처리에_들어오지_못한다() {
        assertThat(mvc.get().uri("/members").accept(MediaType.TEXT_HTML))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().endsWith("/login");
        assertThat(mvc.get().uri("/members/member000001").accept(MediaType.TEXT_HTML))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().endsWith("/login");
        assertThat(mvc.post().uri("/members/member000001/withdraw").param("confirm", "true").with(csrf())
                .accept(MediaType.TEXT_HTML))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().endsWith("/login");
    }

    @Test
    void 탈퇴_처리는_폼_토큰_없이_받지_않는다() {
        assertThat(mvc.post().uri("/members/member000001/withdraw").param("confirm", "true").with(operator()))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void 확인_체크_없이는_탈퇴_처리하지_않는다() {
        assertThat(mvc.post().uri("/members/member000001/withdraw").with(operator()).with(csrf()))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mvc.post().uri("/members/member000001/withdraw").param("confirm", "false")
                .with(operator()).with(csrf()))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void 탈퇴_처리를_backend에_한_번_보내고_운영자를_남긴다(CapturedOutput output) {
        expectWithdraw().andRespond(request -> {
            assertThat(output).contains("회원 탈퇴 요청: memberId=AbCdEf123456, operator=octocat")
                    .doesNotContain("회원 탈퇴 처리:");
            return withNoContent().createResponse(request);
        });

        assertThat(mvc.post().uri("/members/AbCdEf123456/withdraw").param("confirm", "true")
                .with(operator()).with(csrf()))
                .hasStatus(HttpStatus.FOUND)
                .redirectedUrl().isEqualTo("/members/AbCdEf123456");
        assertThat(output).contains("회원 탈퇴 처리: memberId=AbCdEf123456, operator=octocat").doesNotContain(KEY);
    }

    @Test
    void 탈퇴_처리가_실패하면_다시_보내지_않는다(CapturedOutput output) {
        expectWithdraw().andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThat(mvc.post().uri("/members/AbCdEf123456/withdraw").param("confirm", "true")
                .with(operator()).with(csrf()))
                .hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(output)
                .contains("백엔드 회원 API 호출 실패: 500 INTERNAL_SERVER_ERROR, memberId=AbCdEf123456, operator=octocat")
                .doesNotContain("회원 탈퇴 처리:");
    }

    @Test
    void 결과를_모르는_탈퇴_실패에도_요청한_운영자가_남는다(CapturedOutput output) {
        expectWithdraw().andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThat(mvc.post().uri("/members/AbCdEf123456/withdraw").param("confirm", "true")
                .with(operator()).with(csrf()))
                .hasStatus(HttpStatus.BAD_GATEWAY);
        assertThat(output).contains("회원 탈퇴 요청: memberId=AbCdEf123456, operator=octocat",
                        "백엔드 회원 API 호출 실패: java.net.SocketTimeoutException, memberId=AbCdEf123456, operator=octocat")
                .doesNotContain("회원 탈퇴 처리:", KEY);
    }

    /** 목록과 상태별 건수를 차례로 부른다. 쿼리는 인코딩된 문자열 그대로 비교한다. */
    private void expectSearch(String listQuery, String countsQuery, String list, String counts) {
        expectList(listQuery, list);
        expectCounts(countsQuery).andRespond(withSuccess(counts, MediaType.APPLICATION_JSON));
    }

    private void expectList(String query, String response) {
        expectList(query).andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
    }

    private ResponseActions expectList(String query) {
        return expect(BACKEND + query, HttpMethod.GET);
    }

    private ResponseActions expectCounts(String query) {
        return expect(BACKEND + "/counts" + query, HttpMethod.GET);
    }

    private ResponseActions expectDetail(String encodedId) {
        return expect(BACKEND + "/" + encodedId, HttpMethod.GET);
    }

    private ResponseActions expectWithdraw() {
        return expect(BACKEND + "/AbCdEf123456/withdraw", HttpMethod.POST);
    }

    private ResponseActions expect(String url, HttpMethod httpMethod) {
        return backend.expect(requestTo(url)).andExpect(method(httpMethod))
                .andExpect(header(BackendClientConfig.SECRET_KEY_HEADER, KEY));
    }

    private static ResponseCreator memberNotFound() {
        return withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_PROBLEM_JSON).body("""
                {"type":"about:blank","title":"Not Found","status":404,"detail":"회원을 찾을 수 없습니다.",\
                "instance":"/v1/admin/members/x","code":"MEMBER_NOT_FOUND"}""");
    }

    private static String member(String id, String provider, String name, String email, String joinedAt,
            String termsAgreedAt, String withdrawnAt) {
        return """
                {"id":"%s","provider":"%s","name":"%s","email":%s,"joinedAt":"%s","termsAgreedAt":"%s",\
                "withdrawnAt":%s}""".formatted(id, provider, name, email, joinedAt, termsAgreedAt, withdrawnAt);
    }

    private static String detail(String label, String value) {
        return "<dt>" + label + "</dt>\\s*<dd>" + Pattern.quote(value) + "</dd>";
    }

    private static String page(int page, long totalCount, String... items) {
        return """
                {"items":[%s],"page":%d,"size":20,"totalCount":%d,"hasNext":%b}"""
                .formatted(String.join(",", items), page, totalCount, page * 20L + items.length < totalCount);
    }

    private static String counts(long active, long withdrawn) {
        return """
                {"activeCount":%d,"withdrawnCount":%d}""".formatted(active, withdrawn);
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
