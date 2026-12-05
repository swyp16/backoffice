package kr.moadream.backoffice.faq.adapter.outbound.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.Instant;
import kr.moadream.backoffice.faq.application.port.in.FaqAccessException;
import kr.moadream.backoffice.faq.application.port.in.FaqAccessException.Reason;
import kr.moadream.backoffice.faq.application.port.in.FaqUseCase.FaqData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

class FaqHttpClientTest {

    private static final String BASE_URL = "https://backend.example";
    private static final String PATH = "/v1/admin/faqs";
    private static final String ID = "a1B2c3D4e5F6";
    private static final String JSON = """
            {"id":"a1B2c3D4e5F6","question":"질문","answer":"답변","displayOrder":2,
             "visible":true,"updatedAt":"2026-12-05T06:00:00Z"}
            """;
    private static final FaqData FAQ =
            new FaqData(ID, "질문", "답변", 2, true, Instant.parse("2026-12-05T06:00:00Z"));

    private final RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final FaqHttpClient client = new FaqHttpClient(builder.build());

    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    @Test
    void 인증_구현이_없으면_활성화할_수_없다() {
        new ApplicationContextRunner()
                .withUserConfiguration(FaqHttpConfiguration.class)
                .withBean(RestClient.Builder.class, RestClient::builder)
                .withPropertyValues("backoffice.faq.enabled=true", "backoffice.faq.base-url=" + BASE_URL)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(NoSuchBeanDefinitionException.class)
                            .hasStackTraceContaining("faqServiceAuthentication");
                });
    }

    @Test
    void 목록과_상세_응답을_매핑한다() {
        server.expect(requestTo(BASE_URL + PATH)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + JSON + "]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + PATH + "/" + ID)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(JSON, MediaType.APPLICATION_JSON));

        assertThat(client.list()).containsExactly(FAQ);
        assertThat(client.detail(ID)).isEqualTo(FAQ);
    }

    @Test
    void 빈_배열은_빈_목록이다() {
        server.expect(requestTo(BASE_URL + PATH)).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThat(client.list()).isEmpty();
    }

    @Test
    void 등록과_수정은_내용만_전송한다() {
        String body = """
                {"question":"질문","answer":"답변"}
                """;
        server.expect(requestTo(BASE_URL + PATH)).andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json(body, JsonCompareMode.STRICT))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body(JSON));
        server.expect(requestTo(BASE_URL + PATH + "/" + ID)).andExpect(method(HttpMethod.PATCH))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json(body, JsonCompareMode.STRICT))
                .andRespond(withSuccess(JSON, MediaType.APPLICATION_JSON));

        assertThat(client.create("질문", "답변")).isEqualTo(FAQ);
        assertThat(client.update(ID, "질문", "답변")).isEqualTo(FAQ);
    }

    @Test
    void 노출_변경은_불리언만_전송한다() {
        String url = BASE_URL + PATH + "/" + ID + "/visibility";
        server.expect(requestTo(url)).andExpect(method(HttpMethod.PATCH))
                .andExpect(content().json("{\"visible\":false}", JsonCompareMode.STRICT))
                .andRespond(withSuccess(JSON.replace("true", "false"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andExpect(method(HttpMethod.PATCH))
                .andExpect(content().json("{\"visible\":true}", JsonCompareMode.STRICT))
                .andRespond(withSuccess(JSON, MediaType.APPLICATION_JSON));

        assertThat(client.changeVisibility(ID, false).visible()).isFalse();
        assertThat(client.changeVisibility(ID, true).visible()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
            "400, BAD_REQUEST, INVALID_INPUT",
            "401, UNAUTHORIZED, ACCESS_DENIED",
            "403, FORBIDDEN, ACCESS_DENIED",
            "404, FAQ_NOT_FOUND, NOT_FOUND",
            "404, ROUTE_NOT_FOUND, UNAVAILABLE",
            "500, INTERNAL_SERVER_ERROR, UNAVAILABLE"
    })
    void 오류를_변환하고_쓰기_요청을_재시도하지_않는다(int status, String code, Reason reason) {
        server.expect(requestTo(BASE_URL + PATH + "/" + ID)).andExpect(method(HttpMethod.PATCH))
                .andRespond(withStatus(HttpStatus.valueOf(status)).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body("{\"status\":" + status + ",\"code\":\"" + code + "\"}"));

        assertThatThrownBy(() -> client.update(ID, "질문", "답변")).isInstanceOfSatisfying(
                FaqAccessException.class, failure -> assertThat(failure.reason()).isEqualTo(reason));
    }

    @Test
    void 응답_타임아웃과_연결_실패를_변환한다() throws Exception {
        HttpServer loopback = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        FaqHttpClient transport = new FaqHttpClient(RestClient.builder()
                .baseUrl("http://127.0.0.1:" + loopback.getAddress().getPort())
                .requestFactory(FaqHttpConfiguration.requestFactory(Duration.ofSeconds(1), Duration.ofMillis(250)))
                .build());
        loopback.createContext(PATH, exchange -> {
            try {
                Thread.sleep(Duration.ofSeconds(2));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        loopback.start();
        try {
            assertTransportFailure(transport, java.net.http.HttpTimeoutException.class);
        } finally {
            loopback.stop(0);
        }
        assertTransportFailure(transport, java.net.ConnectException.class);
    }

    private static void assertTransportFailure(FaqHttpClient transport, Class<? extends Throwable> cause) {
        assertThatThrownBy(transport::list).isInstanceOfSatisfying(FaqAccessException.class, failure -> {
            assertThat(failure.reason()).isEqualTo(Reason.UNAVAILABLE);
            assertThat(failure).hasCauseInstanceOf(ResourceAccessException.class);
            assertThat(failure.getCause()).hasCauseInstanceOf(cause);
        });
    }
}
