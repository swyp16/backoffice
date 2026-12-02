package kr.moadream.backoffice.member;

import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import kr.moadream.backoffice.common.CommonConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
class MemberService {

    static final int PAGE_SIZE = 20;

    private static final Logger log = LoggerFactory.getLogger(MemberService.class);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm")
            .withZone(CommonConfig.KST);

    private final MemberRepository members;
    private final RefreshTokenRepository refreshTokens;
    private final Clock clock;

    MemberService(MemberRepository members, RefreshTokenRepository refreshTokens, Clock clock) {
        this.members = members;
        this.refreshTokens = refreshTokens;
        this.clock = clock;
    }

    MemberListResponse search(MemberSearchRequest query) {
        long active = members.count(matching(query, MemberStatus.ACTIVE));
        long withdrawn = members.count(matching(query, MemberStatus.WITHDRAWN));
        long matched = query.status() == null ? active + withdrawn
                : query.status() == MemberStatus.ACTIVE ? active : withdrawn;
        int totalPages = (int) Math.max(1, (matched + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.min(query.page(), totalPages);

        Sort.Direction direction = query.oldestFirst() ? Sort.Direction.ASC : Sort.Direction.DESC;
        Sort sort = Sort.by(direction, "createdAt").and(Sort.by(direction, "id"));
        List<Member> found = members.findAll(matching(query, query.status()),
                PageRequest.of(page - 1, PAGE_SIZE, sort)).getContent();

        List<StatusChipResponse> chips = List.of(
                new StatusChipResponse("전체", active + withdrawn, query.statusUrl(null), query.status() == null),
                chip(query, MemberStatus.ACTIVE, active),
                chip(query, MemberStatus.WITHDRAWN, withdrawn));

        List<MemberRowResponse> rows = found.stream().map(member -> new MemberRowResponse(member.getId(),
                member.getName(), member.getEmail(), member.getProvider().getLabel(), member.isWithdrawn(),
                TIME.format(member.getCreatedAt()))).toList();
        return new MemberListResponse(rows, chips, matched, page, totalPages);
    }

    MemberDetailResponse get(String id) {
        Member member = find(id);
        return new MemberDetailResponse(member.getId(), member.getName(), member.getEmail(),
                member.getProvider().getLabel(), member.isWithdrawn(), TIME.format(member.getCreatedAt()),
                TIME.format(member.getTermsAgreedAt()),
                member.isWithdrawn() ? TIME.format(member.getWithdrawnAt()) : null);
    }

    @Transactional
    void withdraw(String id, String operator) {
        Member member = members.findForUpdateById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (member.isWithdrawn()) {
            return;
        }
        member.withdraw(Instant.now(clock));
        int deleted = refreshTokens.deleteByMemberId(id);
        log.info("회원 탈퇴 처리: memberId={}, operator={}, refreshTokens={}", id, operator, deleted);
    }

    private Member find(String id) {
        return members.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private static StatusChipResponse chip(MemberSearchRequest query, MemberStatus status, long count) {
        return new StatusChipResponse(status.getLabel(), count, query.statusUrl(status), query.status() == status);
    }

    private static Specification<Member> matching(MemberSearchRequest query, MemberStatus status) {
        return (root, criteria, cb) -> {
            List<Predicate> where = new ArrayList<>();
            if (!query.q().isEmpty()) {
                String like = "%" + escapeLike(query.q().toLowerCase(Locale.ROOT)) + "%";
                where.add(cb.or(
                        cb.like(cb.lower(root.get("name")), like, '\\'),
                        cb.like(cb.lower(root.get("email")), like, '\\'),
                        cb.equal(root.get("id"), query.q())));
            }
            if (query.provider() != null) {
                where.add(cb.equal(root.get("provider"), query.provider()));
            }
            if (status == MemberStatus.ACTIVE) {
                where.add(cb.isNull(root.get("withdrawnAt")));
            } else if (status == MemberStatus.WITHDRAWN) {
                where.add(cb.isNotNull(root.get("withdrawnAt")));
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
