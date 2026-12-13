package kr.moadream.backoffice.funding;

public record FundingRowResponse(String id, String recipientName, String type, FundingStatus status, String ownerId,
        long goalAmount, String endDate, String openedAt) {
}
