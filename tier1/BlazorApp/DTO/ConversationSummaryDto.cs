namespace BlazorApp.DTO;

public record ConversationSummaryDto(
    int Id,
    int ItemId,
    string ItemName,
    int OwnerId,
    string OwnerName,
    int BuyerId,
    string BuyerName);