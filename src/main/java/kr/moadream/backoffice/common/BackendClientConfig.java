package kr.moadream.backoffice.common;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatusCode;
import org.springframework.util.Assert;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * backend 관리자 API를 부르는 클라이언트. 타임아웃과 리다이렉트는 spring.http.clients.* 로 정한다.
 * 리다이렉트는 따라가지 않고 오류로 본다.
 */
@Configuration(proxyBeanMethods = false)
public class BackendClientConfig {

    public static final String SECRET_KEY_HEADER = "X-Backoffice-Secret-Key";

    @Bean
    public RestClient backendClient(RestClient.Builder builder,
            @Value("${backoffice.backend.base-url}") String baseUrl,
            @Value("${backoffice.backend.secret-key}") String secretKey) {
        Assert.hasText(baseUrl, "backoffice.backend.base-url is empty");
        Assert.hasText(secretKey, "backoffice.backend.secret-key is empty");
        return builder.baseUrl(baseUrl).defaultHeader(SECRET_KEY_HEADER, secretKey)
                .defaultStatusHandler(HttpStatusCode::is3xxRedirection, (request, response) -> {
                    throw new RestClientResponseException("Redirect not followed", response.getStatusCode(),
                            response.getStatusText(), null, null, null);
                })
                .build();
    }
}
