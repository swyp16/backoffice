package kr.moadream.backoffice.faq;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import kr.moadream.backoffice.common.CommonConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

/**
 * backend 관리자 FAQ API를 불러 화면 값으로 바꾼다. 쓰기 요청은 다시 보내지 않는다.
 */
@Service
class FaqService {

    private static final Logger log = LoggerFactory.getLogger(FaqService.class);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm")
            .withZone(CommonConfig.KST);
    private static final String FAQS = "/v1/admin/faqs";

    private final RestClient backend;

    FaqService(RestClient backend) {
        this.backend = backend;
    }

    /** backend는 숨김을 포함한 전체를 표시 순서대로 준다. 필터와 건수는 이 목록으로 만든다. */
    FaqListResponse list(FaqListRequest query) {
        List<ApiFaq> faqs = Arrays.asList(call(() -> backend.get().uri(FAQS).retrieve().body(ApiFaq[].class),
                null, false));
        if (faqs.contains(null)) {
            throw unavailable("빈 항목", null);
        }
        long visible = faqs.stream().filter(ApiFaq::visible).count();
        List<FaqChipResponse> chips = List.of(
                new FaqChipResponse("전체", faqs.size(), query.url(null, query.id()), query.status() == null),
                chip(query, FaqStatus.VISIBLE, visible),
                chip(query, FaqStatus.HIDDEN, faqs.size() - visible));
        List<FaqRowResponse> rows = faqs.stream()
                .filter(faq -> query.status() == null || faq.visible() == (query.status() == FaqStatus.VISIBLE))
                .map(FaqService::row).toList();
        FaqRowResponse selected = faqs.stream().filter(faq -> faq.id().equals(query.id())).findFirst()
                .map(FaqService::row).orElse(null);
        return new FaqListResponse(rows, chips, selected);
    }

    /** 결과를 모르는 실패(타임아웃 등)에도 누가 요청했는지 남도록 요청 전에 먼저 기록한다. 질문·답변은 남기지 않는다. */
    String create(FaqRequest form, String operator) {
        String target = "operator=" + operator;
        log.info("FAQ 등록 요청: {}", target);
        ApiFaq created = call(() -> backend.post().uri(FAQS).contentType(MediaType.APPLICATION_JSON)
                .body(ApiContent.of(form)).retrieve().body(ApiFaq.class), target, true);
        log.info("FAQ 등록: faqId={}, {}", created.id(), target);
        return created.id();
    }

    void update(String id, FaqRequest form, String operator) {
        String target = "faqId=" + id + ", operator=" + operator;
        log.info("FAQ 수정 요청: {}", target);
        call(() -> backend.patch().uri(FAQS + "/{id}", id).contentType(MediaType.APPLICATION_JSON)
                .body(ApiContent.of(form)).retrieve().body(ApiFaq.class), target, true);
        log.info("FAQ 수정: {}", target);
    }

    void changeVisibility(String id, boolean visible, String operator) {
        String target = "faqId=" + id + ", visible=" + visible + ", operator=" + operator;
        log.info("FAQ 노출 변경 요청: {}", target);
        call(() -> backend.patch().uri(FAQS + "/{id}/visibility", id).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("visible", visible)).retrieve().body(ApiFaq.class), target, false);
        log.info("FAQ 노출 변경: {}", target);
    }

    private static FaqRowResponse row(ApiFaq faq) {
        return new FaqRowResponse(faq.id(), faq.question(), faq.answer(), faq.visible(),
                TIME.format(faq.updatedAt()));
    }

    private static FaqChipResponse chip(FaqListRequest query, FaqStatus status, long count) {
        return new FaqChipResponse(status.getLabel(), count, query.url(status, query.id()), query.status() == status);
    }

    /** formInput이면 backend 400(빈 값, 길이 초과 등)을 운영자가 고칠 입력 오류로 돌려준다. */
    private static <T> T call(Supplier<T> request, String target, boolean formInput) {
        T result;
        try {
            result = request.get();
        } catch (HttpClientErrorException.BadRequest e) {
            if (formInput) {
                log.warn("FAQ 입력 거절: {}", target);
                throw new InvalidInputException();
            }
            throw unavailable(e.getStatusCode(), target);
        } catch (HttpClientErrorException.NotFound e) {
            if (faqNotFound(e)) {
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

    private static boolean faqNotFound(HttpClientErrorException.NotFound e) {
        try {
            Problem problem = e.getResponseBodyAs(Problem.class);
            return problem != null && "FAQ_NOT_FOUND".equals(problem.code());
        } catch (RuntimeException notProblem) {
            return false;
        }
    }

    /** 예외 메시지에는 요청 본문(질문·답변)과 응답 본문이 들어갈 수 있어 상태 코드나 원인 클래스만 남긴다. */
    private static ResponseStatusException unavailable(Object reason, String target) {
        log.error("백엔드 FAQ API 호출 실패: {}{}", reason, target == null ? "" : ", " + target);
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY);
    }

    /** backend가 등록·수정 입력을 거절했다. */
    static final class InvalidInputException extends RuntimeException {

        InvalidInputException() {
            super(null, null, false, false);
        }
    }

    /** 필수 필드가 비면 응답 해석 실패(502)로 본다. */
    private record ApiFaq(String id, String question, String answer, Boolean visible, Instant updatedAt) {

        ApiFaq {
            Objects.requireNonNull(id);
            Objects.requireNonNull(question);
            Objects.requireNonNull(answer);
            Objects.requireNonNull(visible);
            Objects.requireNonNull(updatedAt);
        }
    }

    /** 브라우저는 줄바꿈을 CRLF로 보내지만 글자 수 한도는 줄바꿈을 1자로 센다. CRLF만 LF로 바꾸고 나머지는 그대로 보낸다. */
    private record ApiContent(String question, String answer) {

        static ApiContent of(FaqRequest form) {
            return new ApiContent(lf(form.question()), lf(form.answer()));
        }

        private static String lf(String text) {
            return text == null ? null : text.replace("\r\n", "\n");
        }
    }

    private record Problem(String code) {
    }
}
