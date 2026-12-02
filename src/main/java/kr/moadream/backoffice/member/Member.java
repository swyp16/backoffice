package kr.moadream.backoffice.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import kr.moadream.backoffice.common.persistence.BaseEntity;

@Entity
@Table(name = "members")
class Member extends BaseEntity {

    static final String WITHDRAWN_NAME = "탈퇴한 사용자";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Provider provider;

    @Column(length = 255)
    private String providerUserId;

    @Column(length = 320)
    private String email;

    @Column(nullable = false, length = 20)
    private String name;

    @Column(nullable = false)
    private Instant termsAgreedAt;

    private Instant withdrawnAt;

    protected Member() {
    }

    void withdraw(Instant now) {
        name = WITHDRAWN_NAME;
        email = null;
        providerUserId = null;
        withdrawnAt = now;
    }

    boolean isWithdrawn() {
        return withdrawnAt != null;
    }

    Provider getProvider() {
        return provider;
    }

    String getEmail() {
        return email;
    }

    String getName() {
        return name;
    }

    Instant getTermsAgreedAt() {
        return termsAgreedAt;
    }

    Instant getWithdrawnAt() {
        return withdrawnAt;
    }
}
