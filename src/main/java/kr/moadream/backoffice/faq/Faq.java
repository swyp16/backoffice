package kr.moadream.backoffice.faq;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import kr.moadream.backoffice.common.persistence.BaseEntity;

@Entity
@Table(name = "faqs")
class Faq extends BaseEntity {

    @Column(nullable = false, columnDefinition = "text")
    private String question;

    @Column(nullable = false, columnDefinition = "text")
    private String answer;

    @Column(name = "display_order", nullable = false, updatable = false)
    private int displayOrder;

    @Column(nullable = false)
    private boolean visible;

    protected Faq() {
    }

    Faq(String question, String answer, boolean visible, int displayOrder) {
        update(question, answer, visible);
        this.displayOrder = displayOrder;
    }

    void update(String question, String answer, boolean visible) {
        this.question = question;
        this.answer = answer;
        this.visible = visible;
    }

    String getQuestion() {
        return question;
    }

    String getAnswer() {
        return answer;
    }

    boolean isVisible() {
        return visible;
    }
}
