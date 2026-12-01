package dk.via.sep3.dto;

public record ConversationSummaryResponseDTO(
        int id,
        int itemId,
        String itemName,
        int ownerId,
        String ownerName,
        int buyerId,
        String buyerName
) {
}