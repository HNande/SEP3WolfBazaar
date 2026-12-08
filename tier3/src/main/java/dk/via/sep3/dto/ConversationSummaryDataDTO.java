package dk.via.sep3.dto;

public record ConversationSummaryDataDTO(
        int id,
        int itemId,
        String itemName,
        int ownerId,
        int senderId
) {
}