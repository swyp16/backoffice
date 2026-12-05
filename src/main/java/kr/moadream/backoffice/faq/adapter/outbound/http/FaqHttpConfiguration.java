package kr.moadream.backoffice.faq.adapter.outbound.http;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import kr.moadream.backoffice.faq.application.port.in.FaqUseCase;
import kr.moadream.backoffice.faq.application.port.outbound.FaqAdminApi;
import kr.moadream.backoffice.faq.application.service.FaqService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "backoffice.faq.enabled", havingValue = "true")
class FaqHttpConfiguration {

    @Bean
    FaqAdminApi faqAdminApi(
            RestClient.Builder builder,
            @Value("${backoffice.faq.base-url}") URI baseUrl,
            @Value("${backoffice.faq.connect-timeout:2s}") String connectTimeout,
            @Value("${backoffice.faq.read-timeout:5s}") String readTimeout,
            @Qualifier("faqServiceAuthentication") ClientHttpRequestInterceptor authentication) {
        if (baseUrl.getHost() == null || baseUrl.getRawUserInfo() != null || baseUrl.getRawQuery() != null
                || baseUrl.getRawFragment() != null || !List.of("https", "http").contains(baseUrl.getScheme())) {
            throw new IllegalArgumentException("backoffice.faq.base-url must be an HTTP(S) base URL");
        }
        return new FaqHttpClient(builder
                .baseUrl(baseUrl.toString())
                .requestFactory(requestFactory(DurationStyle.detectAndParse(connectTimeout),
                        DurationStyle.detectAndParse(readTimeout)))
                .requestInterceptor(authentication)
                .defaultHeaders(headers -> headers.setAccept(
                        List.of(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON)))
                .build());
    }

    @Bean
    FaqUseCase faqUseCase(FaqAdminApi api) {
        return new FaqService(api);
    }

    static JdkClientHttpRequestFactory requestFactory(Duration connectTimeout, Duration readTimeout) {
        if (readTimeout.isZero() || readTimeout.isNegative()) {
            throw new IllegalArgumentException("backoffice.faq.read-timeout must be positive");
        }
        HttpClient client = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(readTimeout);
        return factory;
    }
}
