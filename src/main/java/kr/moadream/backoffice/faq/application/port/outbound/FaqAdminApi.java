package kr.moadream.backoffice.faq.application.port.outbound;

import java.util.List;
import kr.moadream.backoffice.faq.application.port.in.FaqUseCase.FaqData;

public interface FaqAdminApi {

    List<FaqData> list();

    FaqData detail(String id);

    FaqData create(String question, String answer);

    FaqData update(String id, String question, String answer);

    FaqData changeVisibility(String id, boolean visible);
}
