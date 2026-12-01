package kr.moadream.backoffice.faq;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import kr.moadream.backoffice.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class FaqControllerTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void clearFaqs() {
        jdbc.update("DELETE FROM faqs");
    }

    @Test
    void 등록_수정_숨김_재노출과_필터별_목록을_검증한다() throws Exception {
        jdbc.update("""
                INSERT INTO faqs (id, created_at, updated_at, question, answer, display_order, visible)
                VALUES ('000000000001', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, '기존 질문', '기존 답변', 8, true)
                """);

        mvc.perform(get("/faqs").param("create", "true").with(oauth2Login()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"true\" required checked=\"checked\"")))
                .andExpect(content().string(containsString("disabled=\"disabled\"")))
                .andExpect(content().string(containsString("name=\"_csrf\"")));

        String location = mvc.perform(post("/faqs").with(oauth2Login()).with(csrf())
                        .param("question", "신규 질문").param("answer", "신규 답변").param("visible", "true"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
        String id = jdbc.queryForObject("SELECT id FROM faqs WHERE display_order = 9", String.class);

        String registered = mvc.perform(get(location).with(oauth2Login()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("FAQ 수정")))
                .andExpect(content().string(containsString("신규 답변")))
                .andExpect(content().string(containsString("전체 2")))
                .andExpect(content().string(containsString("노출 2")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(registered.indexOf("기존 질문")).isLessThan(registered.indexOf("신규 질문"));

        mvc.perform(post("/faqs/{id}", id).with(oauth2Login()).with(csrf())
                        .param("question", "수정 질문").param("answer", "수정 답변").param("visible", "false"))
                .andExpect(status().is3xxRedirection());
        assertThat(jdbc.queryForMap("SELECT question, answer, visible, display_order FROM faqs WHERE id = ?", id))
                .containsEntry("question", "수정 질문").containsEntry("answer", "수정 답변")
                .containsEntry("visible", false).containsEntry("display_order", 9);

        mvc.perform(get("/faqs").with(oauth2Login()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("수정 질문")))
                .andExpect(content().string(containsString("is-muted")));
        mvc.perform(get("/faqs").param("filter", "VISIBLE").with(oauth2Login()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("기존 질문")))
                .andExpect(content().string(not(containsString("수정 질문"))))
                .andExpect(content().string(containsString("전체 2")))
                .andExpect(content().string(containsString("노출 1")))
                .andExpect(content().string(containsString("숨김 1")));
        mvc.perform(get("/faqs").param("filter", "HIDDEN").param("id", id).with(oauth2Login()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("FAQ-02")))
                .andExpect(content().string(containsString("수정 답변")))
                .andExpect(content().string(not(containsString("기존 질문"))));

        mvc.perform(post("/faqs/{id}", id).with(oauth2Login()).with(csrf())
                        .param("question", "수정 질문").param("answer", "수정 답변").param("visible", "true"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/faqs").param("filter", "HIDDEN").with(oauth2Login()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("FAQ 없음")))
                .andExpect(content().string(containsString("노출 2")))
                .andExpect(content().string(containsString("숨김 0")));
    }

    @Test
    void 빈_질문과_공백만_있는_답변은_저장하지_않는다() throws Exception {
        mvc.perform(post("/faqs").with(oauth2Login()).with(csrf())
                        .param("question", "").param("answer", "답변").param("visible", "true"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("role=\"alert\"")));
        mvc.perform(post("/faqs").with(oauth2Login()).with(csrf())
                        .param("question", "질문").param("answer", " \t\u3000").param("visible", "false"))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM faqs", Long.class)).isZero();
    }
}
