package kr.moadream.backoffice.terms;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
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

/**
 * backend 관리자 약관 API를 불러 화면 값으로 바꾼다. 등록은 다시 보내지 않고, 원문은 로그에 남기지 않는다.
 */
@Service
class TermsService {

    private static final Logger log = LoggerFactory.getLogger(TermsService.class);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm")
            .withZone(CommonConfig.KST);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd");
    private static final String TERMS = "/v1/admin/terms";
    private static final int PAGE_SIZE = 20;

    /** backend가 등록을 받지 않은 이유. 운영자가 폼에서 고칠 수 있는 것만 둔다. */
    enum Rejection {
        INVALID,
        CONFLICT
    }

    private final RestClient backend;

    TermsService(RestClient backend) {
        this.backend = backend;
    }

    /** 목록은 최근 버전 먼저(backend 순서)다. 화면 page는 1부터, backend page는 0부터 센다. */
    TermsListResponse list(TermsType type, int page) {
        ApiPage result = call(() -> backend.get().uri(uri -> uri.path(TERMS).queryParam("type", type)
                .queryParam("page", page - 1).queryParam("size", PAGE_SIZE).build())
                .retrieve().body(ApiPage.class), null);
        List<TermsRowResponse> rows = result.items().stream().map(terms -> new TermsRowResponse(terms.id(),
                terms.version(), DATE.format(terms.effectiveDate()), TIME.format(terms.createdAt()), terms.active()))
                .toList();
        long pages = Math.max(1, Math.ceilDiv(result.totalCount(), PAGE_SIZE));
        int totalPages = (int) Math.min(Integer.MAX_VALUE, pages);
        return new TermsListResponse(type, rows, result.totalCount(), page, totalPages);
    }

    TermsDetailResponse get(String id) {
        ApiTerms terms = call(() -> backend.get().uri(TERMS + "/{id}", id).retrieve().body(ApiTerms.class), null);
        return new TermsDetailResponse(terms.id(), terms.type(), terms.version(), terms.content(),
                DATE.format(terms.effectiveDate()), TIME.format(terms.createdAt()), terms.active());
    }

    /**
     * 등록하면 null, backend가 400·409로 받지 않으면 그 이유를 돌려준다.
     * 결과를 모르는 실패(타임아웃 등)에도 누가 요청했는지 남도록 요청 전에 먼저 기록한다.
     */
    Rejection register(TermsRegisterRequest form, String operator) {
        String target = "type=" + form.type() + ", operator=" + operator;
        log.info("약관 등록 요청: {}", target);
        // 브라우저는 textarea 줄바꿈을 CRLF로 보내지만 maxlength는 1자로 센다. 같은 길이로 세도록 LF로 맞춘다.
        ApiRegister body = new ApiRegister(form.type(), form.content().replace("\r\n", "\n"), form.effectiveDate());
        ApiRegistered saved;
        try {
            saved = call(() -> {
                try {
                    return backend.post().uri(TERMS).body(body).retrieve().body(ApiRegistered.class);
                } catch (HttpClientErrorException.BadRequest e) {
                    throw new Rejected(Rejection.INVALID, e);
                } catch (HttpClientErrorException.Conflict e) {
                    if ("TERMS_CONFLICT".equals(problemCode(e))) {
                        throw new Rejected(Rejection.CONFLICT, e);
                    }
                    throw e;
                }
            }, target);
        } catch (Rejected e) {
            log.warn("약관 등록 거절: {}, {}", e.status, target);
            return e.rejection;
        }
        log.info("약관 등록: {}, id={}, version={}", target, saved.id(), saved.version());
        return null;
    }

    private static <T> T call(Supplier<T> request, String target) {
        T result;
        try {
            result = request.get();
        } catch (HttpClientErrorException.NotFound e) {
            if ("TERMS_NOT_FOUND".equals(problemCode(e))) {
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

    private static String problemCode(RestClientResponseException e) {
        try {
            Problem problem = e.getResponseBodyAs(Problem.class);
            return problem == null ? null : problem.code();
        } catch (RuntimeException notProblem) {
            return null;
        }
    }

    /** 예외 메시지에는 요청·응답 본문(원문)이 들어갈 수 있어 상태 코드나 원인 클래스만 남긴다. */
    private static ResponseStatusException unavailable(Object reason, String target) {
        log.error("백엔드 약관 API 호출 실패: {}{}", reason, target == null ? "" : ", " + target);
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY);
    }

    /** 400·409를 call()의 502 처리 밖으로 꺼낸다. */
    private static final class Rejected extends RuntimeException {

        private final Rejection rejection;
        private final transient Object status;

        Rejected(Rejection rejection, RestClientResponseException cause) {
            super(null, null, false, false);
            this.rejection = rejection;
            this.status = cause.getStatusCode();
        }
    }

    private record ApiRegister(TermsType type, String content, String effectiveDate) {
    }

    private record ApiRegistered(String id, int version) {

        ApiRegistered {
            Objects.requireNonNull(id);
        }
    }

    /** 필수 필드가 비면 응답 해석 실패(502)로 본다. */
    private record ApiRow(String id, int version, LocalDate effectiveDate, boolean active, Instant createdAt) {

        ApiRow {
            Objects.requireNonNull(id);
            Objects.requireNonNull(effectiveDate);
            Objects.requireNonNull(createdAt);
        }
    }

    private record ApiTerms(String id, TermsType type, int version, String content, LocalDate effectiveDate,
            boolean active, Instant createdAt) {

        ApiTerms {
            Objects.requireNonNull(id);
            Objects.requireNonNull(type);
            Objects.requireNonNull(content);
            Objects.requireNonNull(effectiveDate);
            Objects.requireNonNull(createdAt);
        }
    }

    /** items가 null이거나 null 항목이 있으면 응답 해석 실패(502)로 본다. */
    private record ApiPage(List<ApiRow> items, long totalCount) {

        ApiPage {
            items = List.copyOf(items);
        }
    }

    private record Problem(String code) {
    }
}
