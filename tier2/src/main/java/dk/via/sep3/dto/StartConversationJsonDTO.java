package dk.via.sep3.dto;

import jakarta.validation.constraints.Positive;

public record StartConversationJsonDTO(
        @Positive(message = "Item id must be a positive integer")
        int itemId,

        @Positive(message = "Owner id must be a positive integer")
        int ownerId,

        @Positive(message = "Buyer id must be a positive integer")
        int buyerId
) {
}