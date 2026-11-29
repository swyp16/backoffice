package kr.moadream.backoffice.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
class OrgMemberUserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {

    static final String ORG = "swyp16";
    static final long ORG_ID = 356_231_298L;

    private static final Logger log = LoggerFactory.getLogger(OrgMemberUserService.class);

    private final OAuth2UserService<OAuth2UserRequest, OAuth2User> delegate = new DefaultOAuth2UserService();
    private final RestClient github;

    OrgMemberUserService(RestClient.Builder builder) {
        this.github = builder.baseUrl("https://api.github.com").build();
    }

    @Override
    public OAuth2User loadUser(OAuth2UserRequest request) {
        if (!isActiveMember(request.getAccessToken().getTokenValue())) {
            log.info("{} 조직의 활성 멤버가 아닌 GitHub 계정의 로그인을 막았다", ORG);
            throw new OAuth2AuthenticationException(new OAuth2Error("not_org_member", ORG + " 조직 멤버가 아니다", null));
        }
        return delegate.loadUser(request);
    }

    boolean isActiveMember(String accessToken) {
        return github.get()
                .uri("/user/memberships/orgs/{org}", ORG)
                .headers(headers -> headers.setBearerAuth(accessToken))
                .exchange((req, res) -> {
                    if (!res.getStatusCode().is2xxSuccessful()) {
                        log.info("GitHub 멤버십 조회 응답: {}", res.getStatusCode().value());
                        return false;
                    }
                    Membership membership = res.bodyTo(Membership.class);
                    return membership != null && membership.isActiveMemberOf(ORG_ID);
                });
    }

    record Membership(String state, String role, Organization organization) {

        boolean isActiveMemberOf(long orgId) {
            return "active".equals(state)
                    && ("admin".equals(role) || "member".equals(role))
                    && organization != null && organization.id() == orgId;
        }
    }

    record Organization(long id) {
    }
}
