package dk.via.sep3.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record SendMessageJsonDTO(
        @Positive(message = "Sender id must be a positive integer")
        int senderId,

        @NotBlank(message = "Message cannot be empty")
        @Size(max = 2000, message = "Message must be at most {max} characters")
        String content
) {
}