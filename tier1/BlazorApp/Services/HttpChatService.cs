using System.Text.Json;
using BlazorApp.DTO;

namespace BlazorApp.Services;

public class HttpChatService : IChatService
{
    private readonly HttpClient _http;

    public HttpChatService(HttpClient httpClient)
    {
        _http = httpClient;
    }

    public async Task<IEnumerable<ConversationSummaryDto>> GetConversationsAsync(int currentUserId)
    {
        var response = await _http.GetAsync($"api/conversation?memberId={currentUserId}");
        return await ReadAsync<List<ConversationSummaryDto>>(response);
    }

    public async Task<IEnumerable<MessageDto>> GetMessagesAsync(int conversationId, int currentUserId)
    {
        var response = await _http.GetAsync($"api/conversation/{conversationId}/messages");
        return await ReadAsync<List<MessageDto>>(response);
    }

    public async Task<MessageDto> SendMessageAsync(int conversationId, int senderId, string content)
    {
        if (string.IsNullOrWhiteSpace(content))
        {
            throw new ArgumentException("Message cannot be empty.", nameof(content));
        }

        var response = await _http.PostAsJsonAsync($"api/conversation/{conversationId}/messages", new
        {
            senderId,
            content = content.Trim()
        });

        return await ReadAsync<MessageDto>(response);
    }

    public async Task<ConversationSummaryDto> GetOrCreateConversationAsync(
        int itemId, string itemName, int ownerId, string ownerName, int buyerId, string buyerName)
    {
        var response = await _http.PostAsJsonAsync("api/conversation", new
        {
            itemId,
            ownerId,
            buyerId
        });

        return await ReadAsync<ConversationSummaryDto>(response);
    }

    private static async Task<T> ReadAsync<T>(HttpResponseMessage response)
    {
        if (!response.IsSuccessStatusCode)
            throw new Exception(await ReadErrorAsync(response));

        return await response.Content.ReadFromJsonAsync<T>()
               ?? throw new InvalidOperationException("Failed to deserialize the server response.");
    }

    private static async Task<string> ReadErrorAsync(HttpResponseMessage response)
    {
        try
        {
            var error = await response.Content.ReadFromJsonAsync<ApiErrorDto>();
            if (!string.IsNullOrWhiteSpace(error?.Message))
                return error.Message;
        }
        catch (Exception ex) when (ex is JsonException or NotSupportedException)
        {
        }

        return $"Request failed (HTTP {(int)response.StatusCode} {response.ReasonPhrase})";
    }
}