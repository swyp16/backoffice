package kr.moadream.backoffice.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.web.client.RestClient;

class OrgMemberUserServiceTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer github = MockRestServiceServer.bindTo(builder).build();
    private final OrgMemberUserService service = new OrgMemberUserService(builder);

    @Test
    void 활성_멤버는_통과한다() {
        expectMembership().andRespond(withSuccess(membership("active", "member", 356231298), MediaType.APPLICATION_JSON));

        assertThat(service.isActiveMember("token")).isTrue();
        github.verify();
    }

    @Test
    void 초대를_수락하지_않은_멤버는_로그인을_막는다() {
        expectMembership().andRespond(withSuccess(membership("pending", "member", 356231298), MediaType.APPLICATION_JSON));

        assertLoginBlocked();
    }

    @Test
    void 결제_담당자는_로그인을_막는다() {
        expectMembership().andRespond(
                withSuccess(membership("active", "billing_manager", 356231298), MediaType.APPLICATION_JSON));

        assertLoginBlocked();
    }

    @Test
    void 이름만_같은_다른_조직이면_로그인을_막는다() {
        expectMembership().andRespond(withSuccess(membership("active", "member", 999), MediaType.APPLICATION_JSON));

        assertLoginBlocked();
    }

    @Test
    void 조직_멤버가_아니면_로그인을_막는다() {
        expectMembership().andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertLoginBlocked();
    }

    @Test
    void 조직이_앱을_승인하지_않았으면_로그인을_막는다() {
        expectMembership().andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertLoginBlocked();
    }

    private void assertLoginBlocked() {
        OAuth2UserRequest request = new OAuth2UserRequest(
                CommonOAuth2Provider.GITHUB.getBuilder("github").clientId("id").build(),
                new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "token", null, null));

        assertThatThrownBy(() -> service.loadUser(request))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class,
                        e -> assertThat(e.getError().getErrorCode()).isEqualTo("not_org_member"));
        github.verify();
    }

    private ResponseActions expectMembership() {
        return github.expect(requestTo("https://api.github.com/user/memberships/orgs/swyp16"))
                .andExpect(header("Authorization", "Bearer token"));
    }

    private static String membership(String state, String role, long orgId) {
        return """
                {"url": "https://api.github.com/orgs/swyp16/memberships/octocat", "state": "%s", "role": "%s",
                 "organization": {"login": "swyp16", "id": %d}, "user": {"login": "octocat"}}
                """.formatted(state, role, orgId);
    }
}
