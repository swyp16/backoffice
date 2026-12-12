package kr.moadream.backoffice.member;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import kr.moadream.backoffice.common.CommonConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriBuilder;

/**
 * backend 관리자 회원 API를 불러 화면 값으로 바꾼다. 쓰기 요청은 다시 보내지 않는다.
 */
@Service
class MemberService {

    private static final Logger log = LoggerFactory.getLogger(MemberService.class);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm")
            .withZone(CommonConfig.KST);
    private static final String MEMBERS = "/v1/admin/members";
    private static final int PAGE_SIZE = 20;

    private final RestClient backend;

    MemberService(RestClient backend) {
        this.backend = backend;
    }

    /** 목록은 가입일 최신순 고정이다. 화면 page는 1부터, backend page는 0부터 센다. */
    MemberListResponse search(MemberSearchRequest query) {
        Map<String, String> variables = Map.of("q", query.q());
        ApiPage result = call(() -> backend.get().uri(uri -> {
            filter(uri.path(MEMBERS), query);
            if (query.status() != null) {
                uri.queryParam("status", query.status());
            }
            return uri.queryParam("page", query.page() - 1).queryParam("size", PAGE_SIZE).build(variables);
        }).retrieve().body(ApiPage.class));
        ApiCounts counts = call(() -> backend.get()
                .uri(uri -> filter(uri.path(MEMBERS + "/counts"), query).build(variables))
                .retrieve().body(ApiCounts.class));

        List<StatusChipResponse> chips = List.of(
                new StatusChipResponse("전체", counts.activeCount() + counts.withdrawnCount(), query.statusUrl(null),
                        query.status() == null),
                chip(query, MemberStatus.ACTIVE, counts.activeCount()),
                chip(query, MemberStatus.WITHDRAWN, counts.withdrawnCount()));
        List<MemberRowResponse> rows = result.items().stream().map(member -> new MemberRowResponse(member.id(),
                member.name(), member.email(), member.provider().getLabel(), member.withdrawnAt() != null,
                TIME.format(member.joinedAt()))).toList();
        long pages = Math.max(1, Math.ceilDiv(result.totalCount(), PAGE_SIZE));
        int totalPages = (int) Math.min(Integer.MAX_VALUE, pages);
        return new MemberListResponse(rows, chips, result.totalCount(), query.page(), totalPages);
    }

    MemberDetailResponse get(String id) {
        ApiMember member = call(() -> backend.get().uri(MEMBERS + "/{id}", id).retrieve().body(ApiMember.class));
        boolean withdrawn = member.withdrawnAt() != null;
        return new MemberDetailResponse(member.id(), member.name(), member.email(), member.provider().getLabel(),
                withdrawn, TIME.format(member.joinedAt()), TIME.format(member.termsAgreedAt()),
                withdrawn ? TIME.format(member.withdrawnAt()) : null);
    }

    /** 결과를 모르는 실패(타임아웃 등)에도 누가 요청했는지 남도록 요청 전에 먼저 기록한다. */
    void withdraw(String id, String operator) {
        String target = "memberId=" + id + ", operator=" + operator;
        log.info("회원 탈퇴 요청: {}", target);
        call(() -> backend.post().uri(MEMBERS + "/{id}/withdraw", id).retrieve().toBodilessEntity(), target);
        log.info("회원 탈퇴 처리: {}", target);
    }

    private static UriBuilder filter(UriBuilder uri, MemberSearchRequest query) {
        if (!query.q().isEmpty()) {
            uri.queryParam("q", "{q}");
        }
        if (query.provider() != null) {
            uri.queryParam("provider", query.provider());
        }
        return uri;
    }

    private static StatusChipResponse chip(MemberSearchRequest query, MemberStatus status, long count) {
        return new StatusChipResponse(status.getLabel(), count, query.statusUrl(status), query.status() == status);
    }

    private static <T> T call(Supplier<T> request) {
        return call(request, null);
    }

    private static <T> T call(Supplier<T> request, String target) {
        T result;
        try {
            result = request.get();
        } catch (HttpClientErrorException.NotFound e) {
            if (memberNotFound(e)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            }
            throw unavailable(e.getStatusCode(), target);
        } catch (RestClientResponseException e) {
            throw unavailable(e.getStatusCode(), target);
        } catch (RestClientException e) {
            throw unavailable(e.getMostSpecificCause().getClass().getName(), target);
        }
        if (result == null) {
            throw unavailable("빈 응답", target);
        }
        return result;
    }

    private static boolean memberNotFound(HttpClientErrorException.NotFound e) {
        try {
            Problem problem = e.getResponseBodyAs(Problem.class);
            return problem != null && "MEMBER_NOT_FOUND".equals(problem.code());
        } catch (RuntimeException notProblem) {
            return false;
        }
    }

    /** 예외 메시지에는 요청 URL(검색어)과 응답 본문이 들어갈 수 있어 상태 코드나 원인 클래스만 남긴다. */
    private static ResponseStatusException unavailable(Object reason, String target) {
        log.error("백엔드 회원 API 호출 실패: {}{}", reason, target == null ? "" : ", " + target);
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY);
    }

    /** 필수 필드가 비면 응답 해석 실패(502)로 본다. */
    private record ApiMember(String id, Provider provider, String name, String email, Instant joinedAt,
            Instant termsAgreedAt, Instant withdrawnAt) {

        ApiMember {
            Objects.requireNonNull(id);
            Objects.requireNonNull(provider);
            Objects.requireNonNull(name);
            Objects.requireNonNull(joinedAt);
            Objects.requireNonNull(termsAgreedAt);
        }
    }

    /** items가 null이거나 null 항목이 있으면 응답 해석 실패(502)로 본다. */
    private record ApiPage(List<ApiMember> items, long totalCount) {

        ApiPage {
            items = List.copyOf(items);
        }
    }

    private record ApiCounts(long activeCount, long withdrawnCount) {
    }

    private record Problem(String code) {
    }
}
