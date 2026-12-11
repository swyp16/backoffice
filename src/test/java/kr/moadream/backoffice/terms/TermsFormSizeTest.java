package kr.moadream.backoffice.terms;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * 실제 서버(Tomcat)가 50,000자 원문의 폼을 끝까지 읽는지 본다. 화면 동작은 TermsControllerTest가 본다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TermsFormSizeTest {

    @LocalServerPort
    int port;

    @Test
    void 가장_긴_50000자_원문의_폼도_서버가_읽는다() throws Exception {
        String worst = form("가".repeat(50_000));

        assertThat(worst.length()).isGreaterThan(450_000);
        assertThat(post(worst)).as("본문을 읽고 폼 토큰이 없어 거절한다").isEqualTo(403);
        assertThat(post(form("가".repeat(250_000)))).as("한도를 넘는 본문은 읽기 전에 막힌다").isEqualTo(413);
    }

    private static String form(String content) {
        return "type=TERMS_OF_SERVICE&effectiveDate=2026-12-20&confirm=true&content="
                + URLEncoder.encode(content, StandardCharsets.UTF_8);
    }

    private int post(String body) throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/terms"))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
        }
    }
}
