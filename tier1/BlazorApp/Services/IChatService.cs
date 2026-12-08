using BlazorApp.DTO;

namespace BlazorApp.Services;

public interface IChatService
{
    Task<IEnumerable<ConversationSummaryDto>> GetConversationsAsync(int currentUserId);
    Task<IEnumerable<MessageDto>> GetMessagesAsync(int conversationId, int currentUserId);
    Task<MessageDto> SendMessageAsync(int conversationId, int senderId, string content);
    Task<ConversationSummaryDto> GetOrCreateConversationAsync(int itemId, string itemName, int ownerId, string ownerName, int buyerId, string buyerName);
}