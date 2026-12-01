using BlazorApp.DTO;

namespace BlazorApp.Services;

public class LocalChatService : IChatService
{
    // Stored instead of the real user id for seeded "own" messages; replaced on read,
    // so every logged in user sees the mock chats from their own side
    private const int MockSelf = -1;

    private const int ItemPageSize = 10;

    private readonly IItemService _itemService;
    private readonly IUserService _userService;
    private readonly object _lock = new();
    private readonly List<ConversationSummaryDto> _conversations = new();
    private readonly Dictionary<int, List<MessageDto>> _messages = new();
    private int _nextMessageId = 1;
    private bool _seeded;

    // Only the chats created at seeding get a mock message history; chats started by users are empty
    private readonly HashSet<int> _mockConversations = new();

    public LocalChatService(IItemService itemService, IUserService userService)
    {
        _itemService = itemService;
        _userService = userService;
    }

    // Keeps the chats in line with the real items of LocalItemService:
    //  - the first call creates one mock chat per existing item, with the item's real owner;
    //  - later calls drop chats whose item was deleted and refresh renamed items / changed owners.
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
                    _mockConversations.Add(_conversations.Count + 1);
                    _conversations.Add(new ConversationSummaryDto(
                        Id: _conversations.Count + 1,
                        ItemId: item.Id,
                        ItemName: item.Name,
                        OwnerId: item.OwnerId,
                        OwnerName: ownerNames[item.OwnerId]));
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

            // Same fallback as on the item page
            names[ownerId] = string.IsNullOrWhiteSpace(name) ? $"User #{ownerId}" : name;
        }

        return names;
    }

    public async Task<IEnumerable<ConversationSummaryDto>> GetConversationsAsync()
    {
        await SyncWithItemsAsync();

        lock (_lock)
        {
            return _conversations.ToList();
        }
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

        var list = new List<MessageDto>
        {
            Msg(conversation.Id, MockSelf, $"Hi! Is \"{conversation.ItemName}\" still available?", now.AddDays(-2)),
            Msg(conversation.Id, owner, "Hi! Yes, it is.", now.AddDays(-2).AddMinutes(4)),
            Msg(conversation.Id, MockSelf, "Great. Could you go a bit lower on the price?", now.AddDays(-2).AddMinutes(9)),
            Msg(conversation.Id, owner, "Maybe, it depends on when you can pick it up.", now.AddDays(-1)),
            Msg(conversation.Id, MockSelf,
                "I can come by on Saturday afternoon. I work until late on weekdays, so the weekend is the only " +
                "option for me, and I would pay in cash right away if we agree on the price.",
                now.AddDays(-1).AddMinutes(12)),
            Msg(conversation.Id, owner, "Saturday works for me.", now.AddHours(-3))
        };

        // One conversation with a long history, to check scrolling
        if (conversation.Id == 1)
        {
            for (var i = 0; i < 30; i++)
            {
                list.Insert(0, Msg(conversation.Id, i % 2 == 0 ? owner : MockSelf,
                    $"Earlier message #{30 - i}", now.AddDays(-10).AddMinutes(-i * 5)));
            }
        }

        return list;
    }

    private MessageDto Msg(int conversationId, int senderId, string content, DateTime createdAt)
        => new(_nextMessageId++, conversationId, senderId, content, createdAt);
    
    public async Task<ConversationSummaryDto> GetOrCreateConversationAsync(int itemId, string itemName, int ownerId, string ownerName)
    {
        // Seed first, otherwise the first seeding would add a second chat for this item
        await SyncWithItemsAsync();

        lock (_lock)
        {
            var existing = _conversations.FirstOrDefault(c => c.ItemId == itemId && c.OwnerId == ownerId);
            if (existing is not null)
            {
                return existing;
            }

            var nextId = _conversations.Count == 0 ? 1 : _conversations.Max(c => c.Id) + 1;
            var created = new ConversationSummaryDto(
                Id: nextId,
                ItemId: itemId,
                ItemName: itemName,
                OwnerId: ownerId,
                OwnerName: string.IsNullOrWhiteSpace(ownerName) ? $"User #{ownerId}" : ownerName);

            _conversations.Add(created);
            return created;
        }
    }
}