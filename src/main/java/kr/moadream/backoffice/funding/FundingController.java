package kr.moadream.backoffice.funding;

import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/** 펀딩은 조회만 한다. 취소와 입금 상태 변경은 개설자가 서비스에서 한다. */
@Controller
@RequestMapping("/fundings")
class FundingController {

    /** backend 펀딩 ID 규칙(NanoID 12자)과 같다. 아니면 backend를 부르지 않고 없는 펀딩으로 본다. */
    private static final Pattern FUNDING_ID = Pattern.compile("[0-9A-Za-z]{12}");

    private final FundingService fundingService;

    FundingController(FundingService fundingService) {
        this.fundingService = fundingService;
    }

    @GetMapping
    String list(@RequestParam(required = false) String q, @ModelAttribute("query") FundingSearchRequest query,
            Model model) {
        if (query.q().length() > FundingSearchRequest.Q_MAX_LENGTH
                || q != null && !FundingSearchRequest.Q_PATTERN.matcher(q).matches()
                || !query.ownerId().isEmpty()
                && !FundingSearchRequest.OWNER_ID_PATTERN.matcher(query.ownerId()).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        model.addAttribute("result", fundingService.search(query));
        model.addAttribute("statuses", FundingStatus.values());
        model.addAttribute("types", FundingType.values());
        return "fundings/list";
    }

    @GetMapping("/{id}")
    String detail(@PathVariable String id, Model model) {
        if (!FUNDING_ID.matcher(id).matches()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("funding", fundingService.get(id));
        return "fundings/detail";
    }
}
