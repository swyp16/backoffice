package kr.moadream.backoffice.faq;

enum FaqFilter {
    ALL, VISIBLE, HIDDEN;

    boolean includes(boolean visible) {
        return this == ALL || (this == VISIBLE) == visible;
    }
}
