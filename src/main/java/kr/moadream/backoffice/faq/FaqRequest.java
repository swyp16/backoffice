package kr.moadream.backoffice.faq;

record FaqRequest(String question, String answer, Boolean visible) {

    public boolean isValid() {
        return hasText(question) && hasText(answer) && visible != null;
    }

    private static boolean hasText(String value) {
        return value != null && value.codePoints()
                .anyMatch(c -> !Character.isWhitespace(c) && !Character.isSpaceChar(c)
                        && c != 0x0085 && c != 0xFEFF);
    }
}
