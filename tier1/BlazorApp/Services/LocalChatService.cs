using BlazorApp.DTO;

namespace BlazorApp.Services;

public class LocalChatService : IChatService
{
    private const int MockSelf = -1;

    private const int MockBuyer = -2;
    private const string MockBuyerName = "Test Buyer";

    private const int ItemPageSize = 10;

    private readonly IItemService _itemService;
    private readonly IUserService _userService;
    private readonly object _lock = new();
    private readonly List<ConversationSummaryDto> _conversations = new();
    private readonly Dictionary<int, List<MessageDto>> _messages = new();
    private int _nextMessageId = 1;
    private bool _seeded;

    private readonly HashSet<int> _mockConversations = new();

    public LocalChatService(IItemService itemService, IUserService userService)
    {
        _itemService = itemService;
        _userService = userService;
    }

    private async Task SyncWithItemsAsync()
    {
        var items = await LoadAllItemsAsync();
        var ownerNames = await LoadOwnerNamesAsync(items.Select(i => i.OwnerId).Distinct());

        lock (_lock)
        {
            if (!_seeded)
            {
                foreach (var item in items)
                {
                    AddMockConversation(item, ownerNames[item.OwnerId], MockSelf, string.Empty);

                    // Chat where the owner is the seller and somebody else wants to buy
                    AddMockConversation(item, ownerNames[item.OwnerId], MockBuyer, MockBuyerName);
                }

                _seeded = true;
                return;
            }

            var itemsById = items.ToDictionary(i => i.Id);

            foreach (var gone in _conversations.Where(c => !itemsById.ContainsKey(c.ItemId)).ToList())
            {
                _conversations.Remove(gone);
                _messages.Remove(gone.Id);
                _mockConversations.Remove(gone.Id);
            }

            for (var i = 0; i < _conversations.Count; i++)
            {
                var conversation = _conversations[i];
                var item = itemsById[conversation.ItemId];
                var ownerName = ownerNames[item.OwnerId];

                if (conversation.ItemName != item.Name
                    || conversation.OwnerId != item.OwnerId
                    || conversation.OwnerName != ownerName)
                {
                    _conversations[i] = conversation with
                    {
                        ItemName = item.Name,
                        OwnerId = item.OwnerId,
                        OwnerName = ownerName
                    };
                }
            }
        }
    }

    private void AddMockConversation(ItemSummaryDto item, string ownerName, int buyerId, string buyerName)
    {
        var id = _conversations.Count + 1;
        _mockConversations.Add(id);
        _conversations.Add(new ConversationSummaryDto(
            Id: id,
            ItemId: item.Id,
            ItemName: item.Name,
            OwnerId: item.OwnerId,
            OwnerName: ownerName,
            BuyerId: buyerId,
            BuyerName: buyerName));
    }

    private async Task<List<ItemSummaryDto>> LoadAllItemsAsync()
    {
        var all = new List<ItemSummaryDto>();

        for (var page = 1; ; page++)
        {
            var batch = (await _itemService.GetItemSummariesAsync(new ItemSearchCriteria { Counter = page })).ToList();
            all.AddRange(batch);

            if (batch.Count < ItemPageSize)
            {
                return all;
            }
        }
    }

    private async Task<Dictionary<int, string>> LoadOwnerNamesAsync(IEnumerable<int> ownerIds)
    {
        var names = new Dictionary<int, string>();

        foreach (var ownerId in ownerIds)
        {
            string? name = null;
            try
            {
                name = (await _userService.GetUserByIdAsync(ownerId))?.MemberName;
            }
            catch (Exception ex)
            {
                Console.WriteLine($"Could not load owner {ownerId}: {ex.Message}");
            }

            names[ownerId] = string.IsNullOrWhiteSpace(name) ? $"User #{ownerId}" : name;
        }

        return names;
    }

    public async Task<IEnumerable<ConversationSummaryDto>> GetConversationsAsync(int currentUserId)
    {
        await SyncWithItemsAsync();

        lock (_lock)
        {
            return _conversations
                .Where(c => IsVisibleTo(c, currentUserId))
                .Select(c => c.BuyerId == MockSelf ? c with { BuyerId = currentUserId } : c)
                .ToList();
        }
    }

    private static bool IsVisibleTo(ConversationSummaryDto conversation, int userId)
    {
        if (conversation.OwnerId == userId)
        {
            return conversation.BuyerId != MockSelf;
        }

        return conversation.BuyerId == userId || conversation.BuyerId == MockSelf;
    }

    public Task<IEnumerable<MessageDto>> GetMessagesAsync(int conversationId, int currentUserId)
    {
        lock (_lock)
        {
            var conversation = _conversations.FirstOrDefault(c => c.Id == conversationId);
            if (conversation is null)
            {
                throw new InvalidOperationException($"Conversation {conversationId} was not found.");
            }

            if (!_messages.TryGetValue(conversationId, out var list))
            {
                list = _mockConversations.Contains(conversationId) ? Seed(conversation) : new List<MessageDto>();
                _messages[conversationId] = list;
            }

            var result = list
                .Select(m => m.SenderId == MockSelf ? m with { SenderId = currentUserId } : m)
                .ToList();

            return Task.FromResult<IEnumerable<MessageDto>>(result);
        }
    }

    public Task<MessageDto> SendMessageAsync(int conversationId, int senderId, string content)
    {
        if (string.IsNullOrWhiteSpace(content))
        {
            throw new ArgumentException("Message cannot be empty.", nameof(content));
        }

        lock (_lock)
        {
            if (_conversations.All(c => c.Id != conversationId))
            {
                throw new InvalidOperationException($"Conversation {conversationId} was not found.");
            }

            if (!_messages.TryGetValue(conversationId, out var list))
            {
                var conversation = _conversations.First(c => c.Id == conversationId);
                list = _mockConversations.Contains(conversationId) ? Seed(conversation) : new List<MessageDto>();
                _messages[conversationId] = list;
            }

            var message = new MessageDto(_nextMessageId++, conversationId, senderId, content.Trim(), DateTime.UtcNow);
            list.Add(message);
            return Task.FromResult(message);
        }
    }

    private List<MessageDto> Seed(ConversationSummaryDto conversation)
    {
        var now = DateTime.UtcNow;
        var owner = conversation.OwnerId;
        var buyer = conversation.BuyerId;

        var list = new List<MessageDto>
        {
            Msg(conversation.Id, buyer, $"Hi! Is \"{conversation.ItemName}\" still available?", now.AddDays(-2)),
            Msg(conversation.Id, owner, "Hi! Yes, it is.", now.AddDays(-2).AddMinutes(4)),
            Msg(conversation.Id, buyer, "Great. Could you go a bit lower on the price?", now.AddDays(-2).AddMinutes(9)),
            Msg(conversation.Id, owner, "Maybe, it depends on when you can pick it up.", now.AddDays(-1)),
            Msg(conversation.Id, buyer,
                "I can come by on Saturday afternoon. I work until late on weekdays, so the weekend is the only " +
                "option for me, and I would pay in cash right away if we agree on the price.",
                now.AddDays(-1).AddMinutes(12)),
            Msg(conversation.Id, owner, "Saturday works for me.", now.AddHours(-3))
        };

        if (conversation.Id == 1)
        {
            for (var i = 0; i < 30; i++)
            {
                list.Insert(0, Msg(conversation.Id, i % 2 == 0 ? owner : buyer,
                    $"Earlier message #{30 - i}", now.AddDays(-10).AddMinutes(-i * 5)));
            }
        }

        return list;
    }

    private MessageDto Msg(int conversationId, int senderId, string content, DateTime createdAt)
        => new(_nextMessageId++, conversationId, senderId, content, createdAt);
    
    public async Task<ConversationSummaryDto> GetOrCreateConversationAsync(
        int itemId, string itemName, int ownerId, string ownerName, int buyerId, string buyerName)
    {
        await SyncWithItemsAsync();

        lock (_lock)
        {
            var existing = _conversations.FirstOrDefault(c =>
                c.ItemId == itemId
                && c.OwnerId == ownerId
                && (c.BuyerId == buyerId || c.BuyerId == MockSelf));
            if (existing is not null)
            {
                return existing.BuyerId == MockSelf ? existing with { BuyerId = buyerId } : existing;
            }

            var nextId = _conversations.Count == 0 ? 1 : _conversations.Max(c => c.Id) + 1;
            var created = new ConversationSummaryDto(
                Id: nextId,
                ItemId: itemId,
                ItemName: itemName,
                OwnerId: ownerId,
                OwnerName: string.IsNullOrWhiteSpace(ownerName) ? $"User #{ownerId}" : ownerName,
                BuyerId: buyerId,
                BuyerName: string.IsNullOrWhiteSpace(buyerName) ? $"User #{buyerId}" : buyerName);

            _conversations.Add(created);
            return created;
        }
    }
}