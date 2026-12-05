package kr.moadream.backoffice.faq.adapter.outbound.http;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import kr.moadream.backoffice.faq.application.port.in.FaqAccessException;
import kr.moadream.backoffice.faq.application.port.in.FaqAccessException.Reason;
import kr.moadream.backoffice.faq.application.port.in.FaqUseCase.FaqData;
import kr.moadream.backoffice.faq.application.port.outbound.FaqAdminApi;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

class FaqHttpClient implements FaqAdminApi {

    private static final String COLLECTION = "/v1/admin/faqs";
    private static final String ITEM = COLLECTION + "/{id}";

    private final RestClient client;

    FaqHttpClient(RestClient client) {
        this.client = client;
    }

    @Override
    public List<FaqData> list() {
        List<ApiFaqResponse> faqs = read(() -> client.get().uri(COLLECTION).retrieve()
                .toEntity(new ParameterizedTypeReference<List<ApiFaqResponse>>() { }));
        if (faqs.stream().anyMatch(Objects::isNull)) {
            throw new FaqAccessException(Reason.UNAVAILABLE, null);
        }
        return faqs.stream().map(ApiFaqResponse::toData).toList();
    }

    @Override
    public FaqData detail(String id) {
        return read(() -> client.get().uri(ITEM, id).retrieve().toEntity(ApiFaqResponse.class)).toData();
    }

    @Override
    public FaqData create(String question, String answer) {
        return write(client.post().uri(COLLECTION), new ContentRequest(question, answer));
    }

    @Override
    public FaqData update(String id, String question, String answer) {
        return write(client.patch().uri(ITEM, id), new ContentRequest(question, answer));
    }

    @Override
    public FaqData changeVisibility(String id, boolean visible) {
        return write(client.patch().uri(ITEM + "/visibility", id), new VisibilityRequest(visible));
    }

    private FaqData write(RestClient.RequestBodySpec request, Object body) {
        return read(() -> request.contentType(MediaType.APPLICATION_JSON).body(body)
                .retrieve().toEntity(ApiFaqResponse.class)).toData();
    }

    private static <T> T read(Supplier<ResponseEntity<T>> exchange) {
        try {
            ResponseEntity<T> response = exchange.get();
            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new FaqAccessException(Reason.UNAVAILABLE, null);
            }
            return response.getBody();
        } catch (RestClientResponseException exception) {
            throw new FaqAccessException(reason(exception), exception);
        } catch (RestClientException exception) {
            throw new FaqAccessException(Reason.UNAVAILABLE, exception);
        }
    }

    private static Reason reason(RestClientResponseException exception) {
        return switch (exception.getStatusCode().value()) {
            case 400 -> Reason.INVALID_INPUT;
            case 401, 403 -> Reason.ACCESS_DENIED;
            case 404 -> faqNotFound(exception) ? Reason.NOT_FOUND : Reason.UNAVAILABLE;
            default -> Reason.UNAVAILABLE;
        };
    }

    private static boolean faqNotFound(RestClientResponseException exception) {
        try {
            ProblemResponse body = exception.getResponseBodyAs(ProblemResponse.class);
            return body != null && "FAQ_NOT_FOUND".equals(body.code());
        } catch (RestClientException | IllegalStateException exceptionWithoutProblem) {
            return false;
        }
    }

    private record ContentRequest(String question, String answer) {
    }

    private record VisibilityRequest(boolean visible) {
    }

    private record ProblemResponse(String code) {
    }

    private record ApiFaqResponse(
            String id, String question, String answer, Integer displayOrder, Boolean visible, Instant updatedAt) {

        private ApiFaqResponse {
            Objects.requireNonNull(id);
            Objects.requireNonNull(question);
            Objects.requireNonNull(answer);
            Objects.requireNonNull(displayOrder);
            Objects.requireNonNull(visible);
            Objects.requireNonNull(updatedAt);
        }

        FaqData toData() {
            return new FaqData(id, question, answer, displayOrder, visible, updatedAt);
        }
    }
}
