package kr.moadream.backoffice.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import kr.moadream.backoffice.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/**
 * 실제 서버에 요청을 보내 응답을 본다. 애플리케이션까지 오지 못한 요청의 오류도 error.html 과 같은 화면이어야 한다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class HttpResponseTest {

    @LocalServerPort
    int port;

    @ParameterizedTest
    @ValueSource(strings = {"GET /% HTTP/1.1", "GET /%2e%2e/ HTTP/1.1", "GET /a b HTTP/1.1"})
    void 잘못된_요청도_상태_코드만_내린다(String requestLine) throws IOException {
        String response = send(requestLine + "\r\nHost: localhost\r\nConnection: close\r\n\r\n");

        assertThat(response).startsWith("HTTP/1.1 400").contains("요청 실패")
                .doesNotContain("HTTP Status", "Tomcat", "Bad Request");
    }

    @Test
    void 세션_쿠키_이름은_SID다() throws IOException {
        String response = send("GET /oauth2/authorization/github HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n");

        assertThat(response).contains("Set-Cookie: SID=").doesNotContain("JSESSIONID");
    }

    private String send(String request) throws IOException {
        try (Socket socket = new Socket("localhost", port)) {
            OutputStream out = socket.getOutputStream();
            out.write(request.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            InputStream in = socket.getInputStream();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
