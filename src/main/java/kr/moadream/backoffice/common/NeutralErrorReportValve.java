package kr.moadream.backoffice.common;

import java.io.IOException;
import java.io.Writer;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.ErrorReportValve;
import org.apache.coyote.ActionCode;

/**
 * 애플리케이션까지 오지 못한 요청(잘못된 요청 줄, 깨진 인코딩, 너무 큰 헤더 등)의 오류도 error.html 과 같은 화면으로 내린다.
 */
public class NeutralErrorReportValve extends ErrorReportValve {

    @Override
    protected void report(Request request, Response response, Throwable throwable) {
        int status = response.getStatus();
        if (status < 400 || response.getContentWritten() > 0 || !response.setErrorReported()) {
            return;
        }
        AtomicBoolean ioAllowed = new AtomicBoolean(false);
        response.getCoyoteResponse().action(ActionCode.IS_IO_ALLOWED, ioAllowed);
        if (!ioAllowed.get()) {
            return;
        }
        try {
            response.setContentType("text/html");
            response.setCharacterEncoding("utf-8");
            Writer writer = response.getReporter();
            if (writer != null) {
                writer.write("<!DOCTYPE html><html lang=\"ko\"><head><meta charset=\"UTF-8\"><title>요청 실패</title></head>"
                        + "<body><main><h1>요청 실패</h1><p>" + status + "</p></main></body></html>");
                response.finishResponse();
            }
        } catch (IOException | IllegalStateException e) {
            // 응답을 더 쓸 수 없으면 그대로 둔다.
        }
    }
}
