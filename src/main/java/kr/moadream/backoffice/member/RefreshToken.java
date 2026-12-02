package kr.moadream.backoffice.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import kr.moadream.backoffice.common.persistence.BaseEntity;

/**
 * 탈퇴 처리에서 지우기만 한다. 나머지 컬럼은 backend가 쓴다.
 */
@Entity
@Table(name = "refresh_tokens")
class RefreshToken extends BaseEntity {

    @Column(nullable = false, length = 12)
    private String memberId;

    protected RefreshToken() {
    }
}
