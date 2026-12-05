package kr.moadream.backoffice.faq;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(classes = FaqControllerTest.WebConfiguration.class,
        properties = "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
@ActiveProfiles("faq-web-test")
@AutoConfigureMockMvc
class FaqDisabledWebTest {

    @Autowired
    MockMvc mvc;

    @Test
    void 기본_설정에서는_운영자에게도_FAQ_메뉴와_경로를_노출하지_않는다() throws Exception {
        mvc.perform(get("/").with(oauth2Login()))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("FAQ 관리"))));
        mvc.perform(get("/faqs").with(oauth2Login())).andExpect(status().isNotFound());
    }
}
