package kr.moadream.backoffice.inquiry;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import kr.moadream.backoffice.common.CommonConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Service
class InquiryService {

    private static final Logger log = LoggerFactory.getLogger(InquiryService.class);
    private static final String INQUIRIES = "/v1/admin/inquiries";
    private static final int PAGE_SIZE = 20;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm")
            .withZone(CommonConfig.KST);

    private final RestClient backend;

    InquiryService(RestClient backend) {
        this.backend = backend;
    }

    InquiryListResponse list(InquiryListRequest query) {
        ApiPage result = call(() -> backend.get().uri(builder -> builder.path(INQUIRIES)
                .queryParam("page", "{page}")
                .queryParam("size", "{size}")
                .queryParamIfPresent("status", Optional.ofNullable(query.status()))
                .queryParamIfPresent("category", Optional.ofNullable(query.category()))
                .build(query.page() - 1, PAGE_SIZE)).retrieve().body(ApiPage.class), null);

        int totalPages = (int) Math.clamp(Math.ceilDiv(result.totalCount(), PAGE_SIZE), 1, Integer.MAX_VALUE);
        return new InquiryListResponse(result.items().stream().map(ApiInquiry::toRow).toList(),
                result.totalCount(), totalPages);
    }

    InquiryDetailResponse detail(String id) {
        ApiInquiry data = call(() -> backend.get().uri(INQUIRIES + "/{id}", id)
                .retrieve().body(ApiInquiry.class), id);
        if (!id.equals(data.id()) || data.content() == null
                || (data.status() == InquiryStatus.ANSWERED && (data.answer() == null || data.answeredAt() == null))
                || (data.status() == InquiryStatus.WAITING && (data.answer() != null || data.answeredAt() != null))) {
            throw unavailable("상세 필드 불일치", id);
        }
        return new InquiryDetailResponse(data.toRow(), data.requesterId(), data.content(), data.answer(),
                data.answeredAt() == null ? null : TIME.format(data.answeredAt()));
    }

    AnswerResult answer(String id, InquiryAnswerRequest form, String operator) {
        log.info("문의 답변 등록 요청: inquiryId={}, operator={}", id, operator);
        try {
            backend.post().uri(INQUIRIES + "/{id}/answer", id)
                    .contentType(MediaType.APPLICATION_JSON).body(form).retrieve().toBodilessEntity();
            log.info("문의 답변 등록: inquiryId={}, operator={}", id, operator);
            return AnswerResult.SAVED;
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            if (status == 409 && "INQUIRY_ALREADY_ANSWERED".equals(code(e))) {
                return AnswerResult.ALREADY_ANSWERED;
            }
            if (status == 400 && "BAD_REQUEST".equals(code(e))) {
                return AnswerResult.INVALID;
            }
            throw responseError(e, id);
        } catch (RestClientException e) {
            throw unavailable(e.getMostSpecificCause().getClass().getName(), id);
        }
    }

    private static <T> T call(Supplier<T> request, String id) {
        try {
            T result = request.get();
            if (result == null) {
                throw unavailable("빈 응답", id);
            }
            return result;
        } catch (RestClientResponseException e) {
            throw responseError(e, id);
        } catch (RestClientException e) {
            throw unavailable(e.getMostSpecificCause().getClass().getName(), id);
        }
    }

    private static ResponseStatusException responseError(RestClientResponseException e, String id) {
        if (id != null && e.getStatusCode().value() == 404 && "INQUIRY_NOT_FOUND".equals(code(e))) {
            return new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return unavailable(e.getStatusCode(), id);
    }

    private static String code(RestClientResponseException e) {
        try {
            Problem problem = e.getResponseBodyAs(Problem.class);
            return problem == null ? null : problem.code();
        } catch (RuntimeException malformedResponse) {
            return null;
        }
    }

    private static ResponseStatusException unavailable(Object reason, String id) {
        log.error("백엔드 문의 API 호출 실패: {}, inquiryId={}", reason, id);
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY);
    }

    enum AnswerResult {
        SAVED, ALREADY_ANSWERED, INVALID
    }

    private record ApiPage(List<ApiInquiry> items, Long totalCount) {

        ApiPage {
            items = List.copyOf(items);
            if (totalCount == null || totalCount < 0) {
                throw new IllegalArgumentException();
            }
        }
    }

    private record ApiInquiry(String id, String number, InquiryCategory category, String title, String requesterName,
            String requesterId, Instant createdAt, InquiryStatus status, String content, String answer,
            Instant answeredAt) {

        ApiInquiry {
            Objects.requireNonNull(id);
            Objects.requireNonNull(category);
            Objects.requireNonNull(title);
            Objects.requireNonNull(createdAt);
            Objects.requireNonNull(status);
        }

        InquiryRowResponse toRow() {
            return new InquiryRowResponse(id, number == null ? id : number, category, title, requesterName,
                    TIME.format(createdAt), status);
        }
    }

    private record Problem(String code) {
    }
}
