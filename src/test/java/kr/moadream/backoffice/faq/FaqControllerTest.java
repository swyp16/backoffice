package kr.moadream.backoffice.faq;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import kr.moadream.backoffice.faq.application.port.in.FaqAccessException;
import kr.moadream.backoffice.faq.application.port.in.FaqAccessException.Reason;
import kr.moadream.backoffice.faq.application.port.in.FaqUseCase.FaqData;
import kr.moadream.backoffice.faq.application.port.outbound.FaqAdminApi;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(classes = FaqControllerTest.WebConfiguration.class, properties = {
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
    "backoffice.faq.enabled=true"
})
@ActiveProfiles("faq-web-test")
@AutoConfigureMockMvc
class FaqControllerTest {

    private static final String ID = "a1B2c3D4e5F6";
    private static final FaqData VISIBLE = new FaqData(ID, "신규 질문", "신규 답변", 1, true, Instant.EPOCH);
    private static final FaqData HIDDEN = new FaqData(ID, "수정 질문", "수정 답변", 1, false, Instant.EPOCH);

    @Autowired
    MockMvc mvc;

    @MockitoBean(enforceOverride = true)
    FaqAdminApi api;

    @Test
    void 등록_수정_숨김_재노출과_필터별_목록을_검증한다() throws Exception {
        FaqData existing = new FaqData("000000000001", "기존 질문", "기존 답변", 0, true, Instant.EPOCH);
        when(api.list()).thenReturn(List.of(existing));
        mvc.perform(get("/faqs").param("create", "true").with(oauth2Login()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("FAQ 등록")))
                .andExpect(content().string(containsString("disabled=\"disabled\"")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(not(containsString("name=\"visible\""))));

        when(api.create("신규 질문", "신규 답변")).thenReturn(VISIBLE);
        var created = mvc.perform(post("/faqs").with(oauth2Login()).with(csrf())
                        .param("question", "신규 질문").param("answer", "신규 답변"))
                .andExpect(redirectedUrl("/faqs?filter=ALL&id=" + ID))
                .andExpect(flash().attribute("successMessage", "FAQ를 등록했습니다."))
                .andReturn();

        when(api.list()).thenReturn(List.of(existing, VISIBLE));
        when(api.detail(ID)).thenReturn(VISIBLE);
        mvc.perform(get(created.getResponse().getRedirectedUrl()).with(oauth2Login())
                        .flashAttrs(created.getFlashMap()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("FAQ를 등록했습니다.")))
                .andExpect(content().string(containsString("FAQ 수정")))
                .andExpect(content().string(containsString("신규 답변")))
                .andExpect(content().string(containsString("전체 2")))
                .andExpect(content().string(containsString("노출 2")));
        verify(api).detail(ID);

        when(api.update(ID, "수정 질문", "수정 답변"))
                .thenReturn(new FaqData(ID, "수정 질문", "수정 답변", 1, true, Instant.EPOCH));
        mvc.perform(post("/faqs/{id}", ID).with(oauth2Login()).with(csrf())
                        .param("question", "수정 질문").param("answer", "수정 답변"))
                .andExpect(redirectedUrl("/faqs?filter=ALL&id=" + ID))
                .andExpect(flash().attribute("successMessage", "FAQ를 수정했습니다."));

        when(api.changeVisibility(ID, false)).thenReturn(HIDDEN);
        mvc.perform(post("/faqs/{id}/visibility", ID).with(oauth2Login()).with(csrf())
                        .param("visible", "false").param("filter", "VISIBLE"))
                .andExpect(redirectedUrl("/faqs?filter=ALL&id=" + ID))
                .andExpect(flash().attribute("successMessage", "FAQ를 숨겼습니다."));
        when(api.list()).thenReturn(List.of(existing, HIDDEN));
        when(api.detail(ID)).thenReturn(HIDDEN);
        mvc.perform(get("/faqs").param("filter", "VISIBLE").with(oauth2Login()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("기존 질문")))
                .andExpect(content().string(not(containsString("수정 질문"))))
                .andExpect(content().string(containsString("숨김 1")));
        mvc.perform(get("/faqs").param("filter", "HIDDEN").param("id", ID).with(oauth2Login()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("FAQ-02")))
                .andExpect(content().string(containsString("수정 답변")))
                .andExpect(content().string(containsString("재노출")))
                .andExpect(content().string(not(containsString("기존 질문"))));

        when(api.changeVisibility(ID, true)).thenReturn(VISIBLE);
        mvc.perform(post("/faqs/{id}/visibility", ID).with(oauth2Login()).with(csrf()).param("visible", "true"))
                .andExpect(redirectedUrl("/faqs?filter=ALL&id=" + ID))
                .andExpect(flash().attribute("successMessage", "FAQ를 노출했습니다."));
        when(api.list()).thenReturn(List.of(existing, VISIBLE));
        mvc.perform(get("/faqs").param("filter", "HIDDEN").with(oauth2Login()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("FAQ 없음")))
                .andExpect(content().string(containsString("노출 2")))
                .andExpect(content().string(containsString("숨김 0")));
    }

    @Test
    void 빈_질문과_공백만_있는_답변은_저장하지_않는다() throws Exception {
        mvc.perform(post("/faqs").with(oauth2Login()).with(csrf())
                        .param("question", "").param("answer", "답변"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("질문과 답변을 입력해 주세요.")));
        mvc.perform(post("/faqs/{id}", ID).with(oauth2Login()).with(csrf())
                        .param("question", "질문").param("answer", " \t\u3000"))
                .andExpect(status().isBadRequest());
        verify(api, never()).create("", "답변");
        verify(api, never()).update(ID, "질문", " \t\u3000");
    }

    @Test
    void 조회_오류를_빈_목록으로_표시하지_않는다() throws Exception {
        when(api.list()).thenThrow(new FaqAccessException(Reason.UNAVAILABLE, null));

        mvc.perform(get("/faqs").with(oauth2Login()))
                .andExpect(status().isBadGateway())
                .andExpect(content().string(containsString("FAQ를 불러오지 못했습니다.")))
                .andExpect(content().string(not(containsString("FAQ 없음"))));
    }

    @Test
    void 저장에_실패하면_편집_대상과_입력값을_보존한다() throws Exception {
        when(api.update(ID, "입력 질문", "입력 답변"))
                .thenThrow(new FaqAccessException(Reason.UNAVAILABLE, null));
        when(api.list()).thenThrow(new FaqAccessException(Reason.UNAVAILABLE, null));

        mvc.perform(post("/faqs/{id}", ID).with(oauth2Login()).with(csrf())
                        .param("question", "입력 질문").param("answer", "입력 답변"))
                .andExpect(status().isBadGateway())
                .andExpect(content().string(containsString("/faqs/" + ID)))
                .andExpect(content().string(containsString("저장 결과를 확인할 수 없습니다.")))
                .andExpect(content().string(containsString("입력 답변")));
    }

    @Test
    void 없는_FAQ와_접근_권한_오류를_표시한다() throws Exception {
        when(api.detail(ID)).thenThrow(new FaqAccessException(Reason.NOT_FOUND, null));
        when(api.changeVisibility(ID, false)).thenThrow(new FaqAccessException(Reason.ACCESS_DENIED, null));

        mvc.perform(get("/faqs").param("id", ID).with(oauth2Login()))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("FAQ를 찾을 수 없습니다.")));
        mvc.perform(post("/faqs/{id}/visibility", ID).with(oauth2Login()).with(csrf()).param("visible", "false"))
                .andExpect(redirectedUrl("/faqs?filter=ALL"))
                .andExpect(flash().attribute("actionError", "백엔드 FAQ API에 접근할 수 없습니다."));
    }

    @Test
    void 미인증_요청과_CSRF_토큰_없는_쓰기를_막는다() throws Exception {
        mvc.perform(get("/faqs").accept(MediaType.TEXT_HTML))
                .andExpect(redirectedUrl("/login"));
        mvc.perform(post("/faqs").accept(MediaType.TEXT_HTML).with(csrf()))
                .andExpect(redirectedUrl("/login"));
        mvc.perform(post("/faqs").with(oauth2Login())).andExpect(status().isForbidden());
        mvc.perform(post("/faqs/{id}", ID).with(oauth2Login())).andExpect(status().isForbidden());
        mvc.perform(post("/faqs/{id}/visibility", ID).with(oauth2Login()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(api);
    }

    @Configuration(proxyBeanMethods = false)
    @Profile("faq-web-test")
    @EnableAutoConfiguration
    @ComponentScan(basePackages = {
        "kr.moadream.backoffice.faq", "kr.moadream.backoffice.auth", "kr.moadream.backoffice.home"
    })
    static class WebConfiguration {
    }
}
