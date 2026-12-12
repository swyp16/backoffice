package kr.moadream.backoffice.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import kr.moadream.backoffice.common.BackendClientConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.client.RestClient;

@SpringBootTest
@AutoConfigureMockMvc
class InquiryControllerTest {

    private static final String KEY = "test-key";
    private static final String ID = "inquiry00001";
    private static final String BACKEND = "http://backend.test/v1/admin/inquiries";
    private static final String SUMMARY = """
            {"id":"inquiry00001","number":"Q-1035","category":"TRANSFER","title":"송금 문의",
             "requesterName":"김*나","createdAt":"2026-12-12T01:00:00Z","status":"WAITING"}
            """;
    private static final String WAITING = SUMMARY.stripTrailing().replace("}", """
            ,"requesterId":"user_0877","content":"<b>문의 본문</b>","answer":null,"answeredAt":null}
            """);
    private static final String ANSWERED = WAITING.replace("WAITING", "ANSWERED")
            .replace("\"answer\":null", "\"answer\":\"이미 저장된 답변\"")
            .replace("\"answeredAt\":null", "\"answeredAt\":\"2026-12-12T02:00:00Z\"");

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
    void resetBackend() {
        backend.reset();
    }

    @AfterEach
    void verifyBackend() {
        backend.verify();
    }

    @Test
    void 비로그인_요청은_로그인으로_보낸다() {
        assertThat(mvc.get().uri("/inquiries").accept(MediaType.TEXT_HTML))
                .hasStatus(HttpStatus.FOUND).redirectedUrl().endsWith("/login");
    }

    @Test
    void CSRF_토큰이_없는_저장은_403으로_거절한다() {
        assertThat(mvc.post().uri("/inquiries/{id}/answer", ID).with(operator()).param("answer", "답변"))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void 필터와_페이지를_백엔드에_전달하고_목록에_표시한다() {
        expectList("page=1&size=20&status=WAITING&category=TRANSFER", SUMMARY, 55);

        assertThat(get("/inquiries?status=WAITING&category=TRANSFER&page=2")).hasStatusOk().bodyText()
                .contains("문의 관리", "is-active", "답변 대기", "답변 완료", "송금 문의", "Q-1035", "김*나",
                        "송금 및 입금 확인", "2026.12.12 10:00", "55건", "2 / 3", "이전", "다음",
                        "status=WAITING&amp;category=TRANSFER&amp;page=3")
                .doesNotContain(KEY);
    }

    @Test
    void 대기_상세에는_본문과_제한_없는_답변_폼을_표시한다() {
        expectDetail(WAITING);
        expectList("page=0&size=20", SUMMARY, 1);

        assertThat(get("/inquiries?id=" + ID)).hasStatusOk().bodyText()
                .contains("is-selected", "&lt;b&gt;문의 본문&lt;/b&gt;", "user_0877", "변경 취소",
                        "name=\"_csrf\"", "/inquiries/" + ID + "/answer")
                .doesNotContain("<b>문의 본문</b>", "maxlength", "0/1000", "확인 중");
    }

    @Test
    void 답변은_천_자를_넘어도_한_번만_저장하고_상세로_돌아간다() {
        String answer = "가".repeat(1_001);
        backend.expect(requestTo(BACKEND + "/" + ID + "/answer"))
                .andExpect(method(HttpMethod.POST)).andExpect(header(BackendClientConfig.SECRET_KEY_HEADER, KEY))
                .andExpect(jsonPath("$.answer").value(answer + "\n끝")).andRespond(withNoContent());

        assertThat(save(answer + "\r\n끝")).hasStatus(HttpStatus.FOUND)
                .flash().containsEntry("notice", "답변을 등록했습니다.");
    }

    @Test
    void 중복_저장은_안내하고_최신_상세에서_기존_답변을_보인다() {
        backend.expect(requestTo(BACKEND + "/" + ID + "/answer"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body("{\"code\":\"INQUIRY_ALREADY_ANSWERED\"}"));

        expectDetail(ANSWERED);
        expectList("page=1&size=20&status=WAITING", "", 0);

        var post = save("나중에 보낸 답변").exchange();
        assertThat(post).hasStatus(HttpStatus.FOUND).flash().containsEntry("notice", "이미 답변이 등록되었습니다.");
        String location = post.getResponse().getRedirectedUrl();
        assertThat(location).startsWith("/inquiries?").contains("id=" + ID, "status=WAITING", "page=2");

        assertThat(get(location).flashAttrs(post.getMvcResult().getFlashMap())).hasStatusOk().bodyText()
                .contains("이미 답변이 등록되었습니다.", "이미 저장된 답변", "2026.12.12 11:00 등록", "문의 없음")
                .doesNotContain("name=\"answer\"", "나중에 보낸 답변");
    }

    @Test
    void 공백_답변이면_백엔드에_쓰지_않고_다시_입력할_수_있다() {
        expectDetail(WAITING);
        expectList("page=1&size=20&status=WAITING", SUMMARY, 22);

        assertThat(save("   ")).hasStatusOk().bodyText()
                .contains("공백만 입력할 수 없습니다.", "name=\"answer\"", "변경 취소");
    }

    @Test
    void 관리자_경로_미배포를_문의_없음으로_처리하지_않는다() {
        backend.expect(requestTo(BACKEND + "/" + ID)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertThat(get("/inquiries?id=" + ID)).hasStatus(HttpStatus.BAD_GATEWAY);
    }

    private MockMvcRequestBuilder get(String uri) {
        return mvc.get().uri(uri).with(operator());
    }

    private MockMvcRequestBuilder save(String answer) {
        return mvc.post().uri("/inquiries/{id}/answer", ID).with(operator()).with(csrf())
                .param("answer", answer).param("status", "WAITING").param("page", "2");
    }

    private static RequestPostProcessor operator() {
        return oauth2Login().attributes(attributes -> attributes.put("login", "octocat"));
    }

    private void expectDetail(String body) {
        backend.expect(requestTo(BACKEND + "/" + ID)).andExpect(method(HttpMethod.GET))
                .andExpect(header(BackendClientConfig.SECRET_KEY_HEADER, KEY))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
    }

    private void expectList(String query, String items, int count) {
        backend.expect(requestTo(BACKEND + "?" + query)).andExpect(method(HttpMethod.GET))
                .andExpect(header(BackendClientConfig.SECRET_KEY_HEADER, KEY))
                .andRespond(withSuccess("{\"items\":[" + items + "],\"totalCount\":" + count + "}",
                        MediaType.APPLICATION_JSON));
    }
}
