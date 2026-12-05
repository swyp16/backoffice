package kr.moadream.backoffice.faq.application.port.in;

public class FaqAccessException extends RuntimeException {

    private final Reason reason;

    public FaqAccessException(Reason reason, Throwable cause) {
        super(reason.name(), cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    public enum Reason {
        INVALID_INPUT, NOT_FOUND, ACCESS_DENIED, UNAVAILABLE
    }
}
