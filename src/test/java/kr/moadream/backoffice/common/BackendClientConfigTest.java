package kr.moadream.backoffice.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.http.client.autoconfigure.HttpClientAutoConfiguration;
import org.springframework.boot.http.client.autoconfigure.imperative.ImperativeHttpClientAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

class BackendClientConfigTest {

    @Test
    void 설정한_주소로_키를_붙여_보낸다() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer backend = MockRestServiceServer.bindTo(builder).build();
        RestClient client = new BackendClientConfig().backendClient(builder, "http://backend.test", "test-key");
        backend.expect(requestTo("http://backend.test/v1/admin/members/x"))
                .andExpect(header(BackendClientConfig.SECRET_KEY_HEADER, "test-key"))
                .andRespond(withNoContent());

        client.get().uri("/v1/admin/members/x").retrieve().toBodilessEntity();

        backend.verify();
    }

    @Test
    void 주소나_키가_비면_뜨지_않는다() {
        BackendClientConfig config = new BackendClientConfig();

        assertThatThrownBy(() -> config.backendClient(RestClient.builder(), " ", "test-key"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> config.backendClient(RestClient.builder(), "http://backend.test", ""))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 연결_타임아웃은_2초_응답_타임아웃은_5초다() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .run(context -> {
                    Binder binder = Binder.get(context.getEnvironment());
                    assertThat(binder.bind("spring.http.clients.connect-timeout", Duration.class).get())
                            .isEqualTo(Duration.ofSeconds(2));
                    assertThat(binder.bind("spring.http.clients.read-timeout", Duration.class).get())
                            .isEqualTo(Duration.ofSeconds(5));
                });
    }

    @Test
    void 공용_응답_타임아웃이_이_클라이언트에_걸린다() throws Exception {
        HttpServer slow = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        slow.createContext("/", exchange -> {
            try {
                Thread.sleep(Duration.ofSeconds(1));
                exchange.sendResponseHeaders(204, -1);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        slow.start();
        try {
            new ApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(HttpClientAutoConfiguration.class,
                            ImperativeHttpClientAutoConfiguration.class, RestClientAutoConfiguration.class))
                    .withUserConfiguration(BackendClientConfig.class)
                    .withPropertyValues("spring.http.clients.read-timeout=200ms",
                            "backoffice.backend.base-url=http://127.0.0.1:" + slow.getAddress().getPort(),
                            "backoffice.backend.secret-key=test-key")
                    .run(context -> assertThatThrownBy(() -> context.getBean(RestClient.class).get()
                            .uri("/v1/admin/members").retrieve().toBodilessEntity())
                            .isInstanceOf(ResourceAccessException.class));
        } finally {
            slow.stop(0);
        }
    }

    @Test
    void 설정한_대로_리다이렉트를_따라가지_않고_오류로_본다() throws Exception {
        AtomicInteger followed = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/admin/members", exchange -> {
            exchange.getResponseHeaders().add("Location", "/elsewhere");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.createContext("/elsewhere", exchange -> {
            followed.incrementAndGet();
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.start();
        try {
            new ApplicationContextRunner()
                    .withInitializer(new ConfigDataApplicationContextInitializer())
                    .withConfiguration(AutoConfigurations.of(HttpClientAutoConfiguration.class,
                            ImperativeHttpClientAutoConfiguration.class, RestClientAutoConfiguration.class))
                    .withUserConfiguration(BackendClientConfig.class)
                    .withPropertyValues("backoffice.backend.base-url=http://127.0.0.1:" + server.getAddress().getPort())
                    .run(context -> assertThatThrownBy(() -> context.getBean(RestClient.class).get()
                            .uri("/v1/admin/members").retrieve().toBodilessEntity())
                            .isInstanceOfSatisfying(RestClientResponseException.class,
                                    e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FOUND)));
        } finally {
            server.stop(0);
        }
        assertThat(followed).hasValue(0);
    }
}
