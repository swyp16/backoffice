package kr.moadream.backoffice.funding;

import java.util.List;

/**
 * @param canceledAt          취소하지 않았으면 null
 * @param maskedAccountNumber backend가 끝 4자리만 남기고 가려서 준 값
 * @param maskedHolderName    backend가 첫 글자만 남기고 가려서 준 값
 */
public record FundingDetailResponse(String id, String recipientName, String type, FundingStatus status,
        String ownerId, long goalAmount, String endDate, String openedAt, int extensionCount, String canceledAt,
        String participationCode, String bankCode, String maskedAccountNumber, String maskedHolderName,
        List<Item> items) {

    /** storeName, url 은 없으면 null 이다. */
    public record Item(String name, long price, String storeName, String url) {
    }
}
