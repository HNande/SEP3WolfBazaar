namespace BlazorApp.DTO;

public record MessageDto(
    int Id,
    int ConversationId,
    int SenderId,
    string Content,
    DateTime CreatedAt);
