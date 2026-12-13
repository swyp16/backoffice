package kr.moadream.backoffice.funding;

import java.time.Instant;
import java.time.LocalDate;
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

/**
 * backend 관리자 펀딩 API를 불러 화면 값으로 바꾼다. 조회만 한다.
 */
@Service
class FundingService {

    private static final Logger log = LoggerFactory.getLogger(FundingService.class);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm")
            .withZone(CommonConfig.KST);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd");
    private static final String FUNDINGS = "/v1/admin/fundings";
    private static final int PAGE_SIZE = 20;

    private final RestClient backend;

    FundingService(RestClient backend) {
        this.backend = backend;
    }

    /** 목록은 개설일 최신순 고정이다. 화면 page는 1부터, backend page는 0부터 센다. */
    FundingListResponse search(FundingSearchRequest query) {
        Map<String, String> variables = Map.of("q", query.q(), "ownerId", query.ownerId());
        ApiPage result = call(() -> backend.get().uri(uri -> {
            uri.path(FUNDINGS);
            if (!query.q().isEmpty()) {
                uri.queryParam("q", "{q}");
            }
            if (query.status() != null) {
                uri.queryParam("status", query.status());
            }
            if (query.type() != null) {
                uri.queryParam("type", query.type());
            }
            if (!query.ownerId().isEmpty()) {
                uri.queryParam("ownerId", "{ownerId}");
            }
            return uri.queryParam("page", query.page() - 1).queryParam("size", PAGE_SIZE).build(variables);
        }).retrieve().body(ApiPage.class));

        List<FundingRowResponse> rows = result.items().stream().map(funding -> new FundingRowResponse(
                funding.id(), funding.recipientName(), funding.type().getLabel(), funding.status(),
                funding.ownerId(), funding.goalAmount(), DATE.format(funding.endDate()),
                TIME.format(funding.openedAt()))).toList();
        long pages = Math.max(1, Math.ceilDiv(result.totalCount(), PAGE_SIZE));
        int totalPages = (int) Math.min(Integer.MAX_VALUE, pages);
        return new FundingListResponse(rows, result.totalCount(), query.page(), totalPages);
    }

    FundingDetailResponse get(String id) {
        ApiDetail funding = call(() -> backend.get().uri(FUNDINGS + "/{id}", id).retrieve().body(ApiDetail.class));
        return new FundingDetailResponse(funding.id(), funding.recipientName(), funding.type().getLabel(),
                funding.status(), funding.ownerId(), funding.goalAmount(), DATE.format(funding.endDate()),
                TIME.format(funding.openedAt()), funding.extensionCount(),
                funding.canceledAt() == null ? null : TIME.format(funding.canceledAt()),
                funding.participationCode(), funding.bankCode(), funding.maskedAccountNumber(),
                funding.maskedHolderName(),
                funding.items().stream().map(item -> new FundingDetailResponse.Item(item.name(), item.price(),
                        item.storeName(), item.url())).toList());
    }

    private static <T> T call(Supplier<T> request) {
        T result;
        try {
            result = request.get();
        } catch (HttpClientErrorException.NotFound e) {
            if (fundingNotFound(e)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            }
            throw unavailable(e.getStatusCode());
        } catch (RestClientResponseException e) {
            throw unavailable(e.getStatusCode());
        } catch (RestClientException e) {
            throw unavailable(e.getMostSpecificCause().getClass().getName());
        }
        if (result == null) {
            throw unavailable("빈 응답");
        }
        return result;
    }

    private static boolean fundingNotFound(HttpClientErrorException.NotFound e) {
        try {
            Problem problem = e.getResponseBodyAs(Problem.class);
            return problem != null && "FUNDING_NOT_FOUND".equals(problem.code());
        } catch (RuntimeException notProblem) {
            return false;
        }
    }

    /** 예외 메시지에는 요청 URL(검색어)과 응답 본문이 들어갈 수 있어 상태 코드나 원인 클래스만 남긴다. */
    private static ResponseStatusException unavailable(Object reason) {
        log.error("백엔드 펀딩 API 호출 실패: {}", reason);
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY);
    }

    /** 필수 필드가 비면 응답 해석 실패(502)로 본다. */
    private record ApiFunding(String id, FundingType type, FundingStatus status, String recipientName,
            String ownerId, long goalAmount, LocalDate endDate, Instant openedAt) {

        ApiFunding {
            Objects.requireNonNull(id);
            Objects.requireNonNull(type);
            Objects.requireNonNull(status);
            Objects.requireNonNull(recipientName);
            Objects.requireNonNull(ownerId);
            Objects.requireNonNull(endDate);
            Objects.requireNonNull(openedAt);
        }
    }

    /** items가 null이거나 null 항목이 있으면 응답 해석 실패(502)로 본다. */
    private record ApiPage(List<ApiFunding> items, long totalCount) {

        ApiPage {
            items = List.copyOf(items);
        }
    }

    /** 필수 필드가 비면 응답 해석 실패(502)로 본다. canceledAt 은 취소하지 않았으면 null 이다. */
    private record ApiDetail(String id, FundingType type, FundingStatus status, String recipientName,
            String ownerId, long goalAmount, LocalDate endDate, Instant openedAt, int extensionCount,
            Instant canceledAt, String participationCode, String bankCode, String maskedAccountNumber,
            String maskedHolderName, List<ApiItem> items) {

        ApiDetail {
            Objects.requireNonNull(id);
            Objects.requireNonNull(type);
            Objects.requireNonNull(status);
            Objects.requireNonNull(recipientName);
            Objects.requireNonNull(ownerId);
            Objects.requireNonNull(endDate);
            Objects.requireNonNull(openedAt);
            Objects.requireNonNull(participationCode);
            Objects.requireNonNull(bankCode);
            Objects.requireNonNull(maskedAccountNumber);
            Objects.requireNonNull(maskedHolderName);
            items = List.copyOf(items);
        }
    }

    private record ApiItem(String name, long price, String storeName, String url) {

        ApiItem {
            Objects.requireNonNull(name);
        }
    }

    private record Problem(String code) {
    }
}
