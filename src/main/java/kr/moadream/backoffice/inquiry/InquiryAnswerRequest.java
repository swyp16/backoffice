package kr.moadream.backoffice.inquiry;

public record InquiryAnswerRequest(String answer) {

    public InquiryAnswerRequest {
        answer = answer == null ? "" : answer.replace("\r\n", "\n");
    }
}
