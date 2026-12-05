package kr.moadream.backoffice.faq.adapter.in.web;

record FaqRequest(String question, String answer) {

    public boolean isValid() {
        return hasText(question) && hasText(answer);
    }

    private static boolean hasText(String value) {
        return value != null && value.codePoints()
                .anyMatch(c -> !Character.isWhitespace(c) && !Character.isSpaceChar(c)
                        && c != 0x0085 && c != 0xFEFF);
    }
}
