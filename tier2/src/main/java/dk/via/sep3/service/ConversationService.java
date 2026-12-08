package dk.via.sep3.service;

import dk.via.sep3.client.ConversationGrpcClient;
import dk.via.sep3.client.MemberGrpcClient;
import dk.via.sep3.dto.ConversationResponseDTO;
import dk.via.sep3.dto.ConversationSummaryResponseDTO;
import dk.via.sep3.dto.MessageResponseDTO;
import dk.via.sep3.exception.InvalidRequestException;
import dk.via.sep3.exception.UpstreamException;
import dk.via.sep3.generated.AddConversationRequest;
import dk.via.sep3.generated.AddMessageRequest;
import dk.via.sep3.generated.Conversation;
import dk.via.sep3.generated.ConversationSummary;
import dk.via.sep3.generated.Message;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

@Service
public class ConversationService {

    private static final Logger LOG = LoggerFactory.getLogger(ConversationService.class);

    private final ConversationGrpcClient client;
    private final MemberGrpcClient memberClient;

    public ConversationService(ConversationGrpcClient client, MemberGrpcClient memberClient) {
        this.client = client;
        this.memberClient = memberClient;
    }

    public ConversationResponseDTO addConversation(int ownerId, int senderId, int itemListingId) {
        validatePositiveId(ownerId, "Owner id");
        validatePositiveId(senderId, "Sender id");
        validatePositiveId(itemListingId, "Item listing id");

        AddConversationRequest request = AddConversationRequest.newBuilder()
                .setOwnerId(ownerId)
                .setSenderId(senderId)
                .setItemListingId(itemListingId)
                .build();
        return toResponse(client.addConversation(request));
    }

    public ConversationSummaryResponseDTO getOrCreateConversation(int itemId, int ownerId, int buyerId) {
        validatePositiveId(itemId, "Item id");
        validatePositiveId(ownerId, "Owner id");
        validatePositiveId(buyerId, "Buyer id");
        if (ownerId == buyerId) {
            throw new InvalidRequestException("You cannot start a conversation about your own item");
        }

        Optional<ConversationSummary> existing = client.getConversationSummaryList(buyerId).stream()
                .filter(s -> s.getItemId() == itemId
                        && s.getOwnerId() == ownerId
                        && s.getSenderId() == buyerId)
                .findFirst();

        ConversationSummary summary = existing.orElseGet(() -> createConversation(itemId, ownerId, buyerId));
        return toSummaryResponse(summary, new HashMap<>());
    }

    public ConversationResponseDTO getConversation(int id) {
        validatePositiveId(id, "Conversation id");
        return client.getConversation(id)
                .map(ConversationService::toResponse)
                .orElseThrow(() -> new NoSuchElementException("Conversation " + id + " not found"));
    }

    public boolean removeConversation(int id) {
        validatePositiveId(id, "Conversation id");
        return client.removeConversation(id);
    }

    public List<ConversationSummaryResponseDTO> getConversationSummaryList(int memberId) {
        validatePositiveId(memberId, "Member id");

        Map<Integer, String> names = new HashMap<>();
        return client.getConversationSummaryList(memberId).stream()
                .map(summary -> toSummaryResponse(summary, names))
                .toList();
    }

    public MessageResponseDTO addMessage(int conversationId, int senderId, String content) {
        validatePositiveId(conversationId, "Conversation id");
        validatePositiveId(senderId, "Sender id");
        if (content == null || content.isBlank()) {
            throw new InvalidRequestException("Message content must not be blank");
        }

        AddMessageRequest request = AddMessageRequest.newBuilder()
                .setConversationId(conversationId)
                .setSenderId(senderId)
                .setContent(content)
                .build();
        return toResponse(client.addMessage(request));
    }

    private ConversationSummary createConversation(int itemId, int ownerId, int buyerId) {
        Conversation created = client.addConversation(AddConversationRequest.newBuilder()
                .setOwnerId(ownerId)
                .setSenderId(buyerId)
                .setItemListingId(itemId)
                .build());

        return client.getConversationSummaryList(buyerId).stream()
                .filter(s -> s.getId() == created.getId())
                .findFirst()
                .orElseThrow(() -> new UpstreamException(
                        "Created conversation " + created.getId() + " was not found in the member's list", null));
    }

    private static void validatePositiveId(int id, String label) {
        if (id <= 0) {
            throw new InvalidRequestException(label + " must be a positive integer");
        }
    }

    private static ConversationResponseDTO toResponse(Conversation conversation) {
        List<MessageResponseDTO> messages = conversation.getMessagesList().stream()
                .map(ConversationService::toResponse)
                .toList();
        return new ConversationResponseDTO(conversation.getId(), messages);
    }

    private static MessageResponseDTO toResponse(Message message) {
        Instant createdAt = Instant.ofEpochSecond(
                        message.getCreatedAt().getSeconds(), message.getCreatedAt().getNanos())
                .truncatedTo(ChronoUnit.MINUTES);
        return new MessageResponseDTO(
                message.getId(),
                message.getConversationId(),
                message.getSenderId(),
                message.getContent(),
                createdAt);
    }

    private ConversationSummaryResponseDTO toSummaryResponse(ConversationSummary summary, Map<Integer, String> names) {
        int ownerId = summary.getOwnerId();
        int buyerId = summary.getSenderId();
        return new ConversationSummaryResponseDTO(
                summary.getId(),
                summary.getItemId(),
                summary.getItemName(),
                ownerId,
                memberName(ownerId, names),
                buyerId,
                memberName(buyerId, names));
    }

    private String memberName(int memberId, Map<Integer, String> names) {
        return names.computeIfAbsent(memberId, id -> {
            try {
                return memberClient.getMember(id)
                        .map(response -> response.getMember().getMemberName())
                        .filter(name -> !name.isBlank())
                        .orElse("User #" + id);
            } catch (RuntimeException e) {
                LOG.warn("Could not load the name of member {}: {}", id, e.getMessage());
                return "User #" + id;
            }
        });
    }
}