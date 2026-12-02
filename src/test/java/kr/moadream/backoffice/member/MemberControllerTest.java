package kr.moadream.backoffice.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import kr.moadream.backoffice.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MemberControllerTest {

    private static final Instant T0 = Instant.parse("2026-12-01T00:00:00Z");

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM refresh_tokens");
        jdbc.update("DELETE FROM members");
        insertMember("member000001", "KAKAO", "yuna@kakao.com", "김유나", 1);
        insertMember("member000002", "NAVER", "minho@naver.com", "이민호", 2);
        insertMember("member000003", "GOOGLE", "dain@gmail.com", "박다인", 3);
        jdbc.update("UPDATE members SET name = '탈퇴한 사용자', email = NULL, provider_user_id = NULL, "
                + "withdrawn_at = ? WHERE id = 'member000003'", Timestamp.from(T0.plusSeconds(3600)));
    }

    @Test
    void 왼쪽_메뉴에서_회원_관리가_선택된다() {
        assertThat(get("/members")).hasStatusOk().bodyText()
                .containsPattern("class=\"menu-item is-active\"\\s+aria-current=\"page\" href=\"/members\">회원 관리");
    }

    @Test
    void 목록은_가입일_최신순이고_상태별_인원을_보여준다() {
        String body = body(get("/members"));
        assertThat(body.indexOf("박다인")).isLessThan(0);
        assertThat(body.indexOf("이민호")).isLessThan(body.indexOf("김유나"));
        assertThat(body).contains("전체 3", "활동 2", "탈퇴 1", "3명");
    }

    @Test
    void 오래된순으로_정렬한다() {
        String body = body(get("/members?sort=oldest"));
        assertThat(body.indexOf("김유나")).isLessThan(body.indexOf("이민호"));
    }

    @Test
    void 이름_이메일_회원_ID로_검색한다() {
        assertThat(body(get("/members?q=유나"))).contains("김유나").doesNotContain("이민호");
        assertThat(body(get("/members?q=MINHO@NAVER"))).contains("이민호").doesNotContain("김유나");
        assertThat(body(get("/members?q=member000001"))).contains("김유나").doesNotContain("이민호");
        assertThat(body(mvc.get().uri("/members").param("q", "%").with(operator()).exchange())).contains("회원 없음");
        assertThat(body(mvc.get().uri("/members").param("q", "_").with(operator()).exchange())).contains("회원 없음");
    }

    @Test
    void 가입_경로와_상태로_거른다() {
        assertThat(body(get("/members?provider=NAVER"))).contains("이민호").doesNotContain("김유나");
        assertThat(body(get("/members?status=WITHDRAWN"))).contains("탈퇴한 사용자").doesNotContain("김유나", "이민호");
        assertThat(body(get("/members?provider=GOOGLE&status=ACTIVE"))).contains("회원 없음");
    }

    @Test
    void 검색어는_링크에서도_그대로_유지된다() {
        insertMember("member000004", "KAKAO", "a+b@kakao.com", "더하기", 4);

        String body = body(mvc.get().uri("/members").param("q", "a+b").with(operator()).exchange());
        assertThat(body).contains("더하기", "href=\"/members?q=a%2Bb&amp;status=ACTIVE\"");
        assertThat(body(mvc.get().uri("/members").param("q", "a+b").param("status", "ACTIVE")
                .with(operator()).exchange())).contains("더하기");
    }

    @Test
    void 범위를_넘는_페이지는_마지막_페이지를_보여준다() {
        assertThat(body(get("/members?page=107374184"))).contains("김유나", "이민호");
    }

    @Test
    void 스무_명이_넘으면_페이지를_나눈다() {
        for (int i = 10; i < 30; i++) {
            insertMember("member0000" + i, "KAKAO", null, "회원" + i, 100 + i);
        }
        String first = body(get("/members"));
        assertThat(first).contains("23명", "href=\"/members?page=2\"").doesNotContain("김유나");
        assertThat(body(get("/members?page=2"))).contains("김유나", "이민호");
    }

    @Test
    void 상세에_회원_정보와_펀딩_목업을_보여준다() {
        assertThat(body(get("/members/member000001")))
                .contains("김유나", "yuna@kakao.com", "카카오", "2026.12.01 09:01", "연 펀딩", "참여한 펀딩", "목업", "탈퇴 처리");
    }

    @Test
    void 없는_회원은_404다() {
        assertThat(get("/members/nobody000000")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void 탈퇴_처리는_폼_토큰_없이_받지_않는다() {
        assertThat(mvc.post().uri("/members/member000001/withdraw").param("confirm", "true").with(operator()))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void 없는_회원은_탈퇴_처리할_수_없다() {
        assertThat(mvc.post().uri("/members/nobody000000/withdraw").param("confirm", "true")
                .with(operator()).with(csrf()))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void 확인_체크_없이는_탈퇴_처리하지_않는다() {
        assertThat(mvc.post().uri("/members/member000001/withdraw").with(operator()).with(csrf()))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(jdbc.queryForObject("SELECT withdrawn_at IS NULL FROM members WHERE id = 'member000001'",
                Boolean.class)).isTrue();
    }

    @Test
    void 탈퇴하면_개인정보를_지우고_로그인을_끊는다() {
        insertRefreshToken("token0000001", "member000001");
        insertRefreshToken("token0000002", "member000002");

        assertThat(mvc.post().uri("/members/member000001/withdraw").param("confirm", "true")
                .with(operator()).with(csrf()))
                .hasStatus(HttpStatus.FOUND)
                .redirectedUrl().isEqualTo("/members/member000001");

        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM members WHERE id = 'member000001'");
        assertThat(row.get("name")).isEqualTo("탈퇴한 사용자");
        assertThat(row.get("email")).isNull();
        assertThat(row.get("provider_user_id")).isNull();
        assertThat(row.get("provider")).isEqualTo("KAKAO");
        assertThat(row.get("withdrawn_at")).isNotNull();
        assertThat(jdbc.queryForList("SELECT member_id FROM refresh_tokens", String.class))
                .containsExactly("member000002");
        assertThat(body(get("/members/member000001"))).contains("탈퇴한 회원").doesNotContain("되돌릴 수 없음");
    }

    @Test
    void 이미_탈퇴한_회원은_다시_처리하지_않는다() {
        Timestamp before = jdbc.queryForObject("SELECT withdrawn_at FROM members WHERE id = 'member000003'",
                Timestamp.class);

        assertThat(mvc.post().uri("/members/member000003/withdraw").param("confirm", "true")
                .with(operator()).with(csrf())).hasStatus(HttpStatus.FOUND);

        assertThat(jdbc.queryForObject("SELECT withdrawn_at FROM members WHERE id = 'member000003'",
                Timestamp.class)).isEqualTo(before);
    }

    private MvcTestResult get(String uri) {
        return mvc.get().uri(uri).with(operator()).exchange();
    }

    private static String body(MvcTestResult result) {
        assertThat(result).hasStatusOk();
        try {
            return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RequestPostProcessor operator() {
        return oauth2Login().attributes(attributes -> attributes.put("login", "octocat"));
    }

    private void insertMember(String id, String provider, String email, String name, int minutesAfterT0) {
        Timestamp at = Timestamp.from(T0.plusSeconds(60L * minutesAfterT0));
        jdbc.update("INSERT INTO members (id, provider, provider_user_id, email, name, terms_agreed_at, "
                + "created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                id, provider, "pid-" + id, email, name, at, at, at);
    }

    private void insertRefreshToken(String id, String memberId) {
        Timestamp now = Timestamp.from(T0);
        jdbc.update("INSERT INTO refresh_tokens (id, member_id, family_id, token_hash, expires_at, created_at, "
                + "updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                id, memberId, id, "hash-" + id, Timestamp.from(T0.plusSeconds(86400)), now, now);
    }
}
