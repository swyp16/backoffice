package kr.moadream.backoffice.faq.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import kr.moadream.backoffice.faq.application.port.in.FaqAccessException;
import kr.moadream.backoffice.faq.application.port.in.FaqAccessException.Reason;
import kr.moadream.backoffice.faq.application.port.in.FaqUseCase.FaqData;
import kr.moadream.backoffice.faq.application.port.in.FaqUseCase.FaqFilter;
import kr.moadream.backoffice.faq.application.port.in.FaqUseCase.FaqList;
import kr.moadream.backoffice.faq.application.port.outbound.FaqAdminApi;
import org.junit.jupiter.api.Test;

class FaqServiceTest {

    private static final FaqData FAQ = new FaqData("faq", "질문", "답변", 0, true, Instant.EPOCH);
    private static final FaqData HIDDEN = new FaqData("faq", "질문", "답변", 0, false, Instant.EPOCH);

    private final FaqAdminApi api = mock(FaqAdminApi.class);
    private final FaqService service = new FaqService(api);

    @Test
    void 목록과_상세를_조회한다() {
        when(api.list()).thenReturn(List.of(FAQ, HIDDEN));
        when(api.detail("faq")).thenReturn(FAQ);

        assertThat(service.list(FaqFilter.VISIBLE)).isEqualTo(new FaqList(List.of(FAQ), 2, 1, 1));
        assertThat(service.detail("faq")).isEqualTo(FAQ);
    }

    @Test
    void 등록과_수정에_질문과_답변을_전달한다() {
        when(api.create("질문", "답변")).thenReturn(FAQ);
        when(api.update("faq", "질문", "답변")).thenReturn(FAQ);

        assertThat(service.create("질문", "답변")).isEqualTo(FAQ);
        assertThat(service.update("faq", "질문", "답변")).isEqualTo(FAQ);
    }

    @Test
    void 숨김과_재노출에_목표_상태를_전달한다() {
        when(api.changeVisibility("faq", false)).thenReturn(HIDDEN);
        when(api.changeVisibility("faq", true)).thenReturn(FAQ);

        assertThat(service.changeVisibility("faq", false)).isEqualTo(HIDDEN);
        assertThat(service.changeVisibility("faq", true)).isEqualTo(FAQ);
    }

    @Test
    void 백엔드_오류를_호출자에게_전달한다() {
        FaqAccessException failure = new FaqAccessException(Reason.UNAVAILABLE, null);
        when(api.create("질문", "답변")).thenThrow(failure);

        assertThatThrownBy(() -> service.create("질문", "답변")).isSameAs(failure);
        verify(api).create("질문", "답변");
    }
}
