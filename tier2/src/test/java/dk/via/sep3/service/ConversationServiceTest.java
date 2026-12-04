package dk.via.sep3.service;

import com.google.protobuf.Timestamp;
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
import dk.via.sep3.generated.Member;
import dk.via.sep3.generated.MemberResponse;
import dk.via.sep3.generated.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ConversationServiceTest {

    private ConversationGrpcClient client;
    private MemberGrpcClient memberClient;
    private ConversationService service;

    @BeforeEach
    void setUp() {
        client = mock(ConversationGrpcClient.class);
        memberClient = mock(MemberGrpcClient.class);
        service = new ConversationService(client, memberClient);
    }

    @Test
    void one_addConversationBuildsRequestAndMapsResponse() {
        Conversation conversation = Conversation.newBuilder().setId(11).build();
        when(client.addConversation(any(AddConversationRequest.class))).thenReturn(conversation);

        ConversationResponseDTO result = service.addConversation(2, 3, 4);

        assertEquals(11, result.id());
        ArgumentCaptor<AddConversationRequest> request = ArgumentCaptor.forClass(AddConversationRequest.class);
        verify(client).addConversation(request.capture());
        assertEquals(2, request.getValue().getOwnerId());
        assertEquals(3, request.getValue().getSenderId());
        assertEquals(4, request.getValue().getItemListingId());
    }

    @Test
    void one_getConversationMapsMessagesAndTimestamp() {
        Message message = Message.newBuilder()
                .setId(7)
                .setConversationId(11)
                .setSenderId(3)
                .setContent("Hello")
                .setCreatedAt(Timestamp.newBuilder().setSeconds(1_700_000_000).setNanos(123_000_000))
                .build();
        when(client.getConversation(11)).thenReturn(Optional.of(
                Conversation.newBuilder().setId(11).addMessages(message).build()));

        ConversationResponseDTO result = service.getConversation(11);

        assertEquals(11, result.id());
        assertEquals(List.of(new MessageResponseDTO(
                7, 11, 3, "Hello", Instant.parse("2023-11-14T22:13:00Z"))), result.messages());
    }

    @Test
    void one_getConversationSummaryMapsMembersNames() {
        when(client.getConversationSummaryList(3)).thenReturn(List.of(summary(11, 4, "Vintage coat", 2, 3)));
        when(memberClient.getMember(2)).thenReturn(Optional.of(memberResponse(2, "Owner")));
        when(memberClient.getMember(3)).thenReturn(Optional.of(memberResponse(3, "Buyer")));

        List<ConversationSummaryResponseDTO> result = service.getConversationSummaryList(3);

        assertEquals(List.of(new ConversationSummaryResponseDTO(
                11, 4, "Vintage coat", 2, "Owner", 3, "Buyer")), result);
    }

    @Test
    void many_getConversationSummaryLooksUpEachMemberOnlyOnce() {
        when(client.getConversationSummaryList(3)).thenReturn(List.of(
                summary(11, 4, "Vintage coat", 2, 3),
                summary(12, 5, "Old camera", 2, 3)));
        when(memberClient.getMember(2)).thenReturn(Optional.of(memberResponse(2, "Owner")));
        when(memberClient.getMember(3)).thenReturn(Optional.of(memberResponse(3, "Buyer")));

        List<ConversationSummaryResponseDTO> result = service.getConversationSummaryList(3);

        assertEquals(2, result.size());
        verify(memberClient, times(1)).getMember(2);
        verify(memberClient, times(1)).getMember(3);
    }

    @Test
    void boundary_unknownMemberFallsBackToUserId() {
        when(client.getConversationSummaryList(3)).thenReturn(List.of(summary(11, 4, "Vintage coat", 2, 3)));
        when(memberClient.getMember(2)).thenReturn(Optional.empty());
        when(memberClient.getMember(3)).thenReturn(Optional.of(memberResponse(3, "Buyer")));

        List<ConversationSummaryResponseDTO> result = service.getConversationSummaryList(3);

        assertEquals("User #2", result.get(0).ownerName());
        assertEquals("Buyer", result.get(0).buyerName());
    }

    @Test
    void exceptional_memberLookupFailureFallsBackToUserId() {
        when(client.getConversationSummaryList(3)).thenReturn(List.of(summary(11, 4, "Vintage coat", 2, 3)));
        when(memberClient.getMember(2)).thenThrow(new UpstreamException("Tier 3 is down", null));
        when(memberClient.getMember(3)).thenReturn(Optional.of(memberResponse(3, "Buyer")));

        List<ConversationSummaryResponseDTO> result = service.getConversationSummaryList(3);

        assertEquals(1, result.size());
        assertEquals("User #2", result.get(0).ownerName());
        assertEquals("Buyer", result.get(0).buyerName());
    }

    @Test
    void one_getOrCreateConversationReturnsExistingChat() {
        when(client.getConversationSummaryList(3)).thenReturn(List.of(summary(11, 4, "Vintage coat", 2, 3)));
        when(memberClient.getMember(2)).thenReturn(Optional.of(memberResponse(2, "Owner")));
        when(memberClient.getMember(3)).thenReturn(Optional.of(memberResponse(3, "Buyer")));

        ConversationSummaryResponseDTO result = service.getOrCreateConversation(4, 2, 3);

        assertEquals(new ConversationSummaryResponseDTO(11, 4, "Vintage coat", 2, "Owner", 3, "Buyer"), result);
        verify(client, never()).addConversation(any(AddConversationRequest.class));
    }

    @Test
    void zero_getOrCreateConversationCreatesMissingItemChat() {
        ConversationSummary created = summary(12, 4, "Vintage coat", 2, 3);
        // The first list has only a chat about another item, the second one already contains the new chat
        when(client.getConversationSummaryList(3)).thenReturn(
                List.of(summary(11, 5, "Old camera", 2, 3)),
                List.of(summary(11, 5, "Old camera", 2, 3), created));
        when(client.addConversation(any(AddConversationRequest.class)))
                .thenReturn(Conversation.newBuilder().setId(12).build());
        when(memberClient.getMember(2)).thenReturn(Optional.of(memberResponse(2, "Owner")));
        when(memberClient.getMember(3)).thenReturn(Optional.of(memberResponse(3, "Buyer")));

        ConversationSummaryResponseDTO result = service.getOrCreateConversation(4, 2, 3);

        assertEquals(new ConversationSummaryResponseDTO(12, 4, "Vintage coat", 2, "Owner", 3, "Buyer"), result);
        ArgumentCaptor<AddConversationRequest> request = ArgumentCaptor.forClass(AddConversationRequest.class);
        verify(client).addConversation(request.capture());
        assertEquals(2, request.getValue().getOwnerId());
        assertEquals(3, request.getValue().getSenderId());
        assertEquals(4, request.getValue().getItemListingId());
    }

    @Test
    void exceptional_createdChatMissingFromListThrowsUpstreamException() {
        when(client.getConversationSummaryList(3)).thenReturn(List.of());
        when(client.addConversation(any(AddConversationRequest.class)))
                .thenReturn(Conversation.newBuilder().setId(12).build());

        assertThrows(UpstreamException.class, () -> service.getOrCreateConversation(4, 2, 3));
    }

    @Test
    void boundary_getOrCreateConversationRejectsOwnItem() {
        assertThrows(InvalidRequestException.class, () -> service.getOrCreateConversation(4, 2, 2));
        verifyNoInteractions(client, memberClient);
    }

    @Test
    void boundary_getOrCreateConversationRejectsNonPositiveIds() {
        assertThrows(InvalidRequestException.class, () -> service.getOrCreateConversation(0, 2, 3));
        assertThrows(InvalidRequestException.class, () -> service.getOrCreateConversation(4, 0, 3));
        assertThrows(InvalidRequestException.class, () -> service.getOrCreateConversation(4, 2, 0));
        verifyNoInteractions(client, memberClient);
    }

    @Test
    void one_addMessageBuildsRequestAndMapsResponse() {
        Message message = Message.newBuilder()
                .setId(7)
                .setConversationId(11)
                .setSenderId(3)
                .setContent("Hello")
                .build();
        when(client.addMessage(any(AddMessageRequest.class))).thenReturn(message);

        MessageResponseDTO result = service.addMessage(11, 3, "Hello");

        assertEquals(7, result.id());
        assertEquals("Hello", result.content());
        ArgumentCaptor<AddMessageRequest> request = ArgumentCaptor.forClass(AddMessageRequest.class);
        verify(client).addMessage(request.capture());
        assertEquals(11, request.getValue().getConversationId());
        assertEquals(3, request.getValue().getSenderId());
        assertEquals("Hello", request.getValue().getContent());
    }

    @Test
    void zero_getConversationMissingIdThrowsNotFound() {
        when(client.getConversation(11)).thenReturn(Optional.empty());

        assertThrows(NoSuchElementException.class, () -> service.getConversation(11));
    }

    @Test
    void one_removeConversationReturnsClientResult() {
        when(client.removeConversation(11)).thenReturn(true);

        assertTrue(service.removeConversation(11));
        verify(client).removeConversation(11);
    }

    @Test
    void boundary_addConversationRejectsNonPositiveIdsBeforeCallingClient() {
        assertThrows(InvalidRequestException.class, () -> service.addConversation(0, 3, 4));
        assertThrows(InvalidRequestException.class, () -> service.addConversation(2, 0, 4));
        assertThrows(InvalidRequestException.class, () -> service.addConversation(2, 3, 0));
        verifyNoInteractions(client, memberClient);
    }

    @Test
    void boundary_getConversationRejectsNonPositiveIdBeforeCallingClient() {
        assertThrows(InvalidRequestException.class, () -> service.getConversation(0));
        verifyNoInteractions(client, memberClient);
    }

    @Test
    void boundary_removeConversationRejectsNonPositiveIdBeforeCallingClient() {
        assertThrows(InvalidRequestException.class, () -> service.removeConversation(0));
        verifyNoInteractions(client, memberClient);
    }

    @Test
    void boundary_getConversationSummaryRejectsNonPositiveMemberIdBeforeCallingClient() {
        assertThrows(InvalidRequestException.class, () -> service.getConversationSummaryList(0));
        verifyNoInteractions(client, memberClient);
    }

    @Test
    void boundary_addMessageRejectsNonPositiveConversationIdBeforeCallingClient() {
        assertThrows(InvalidRequestException.class, () -> service.addMessage(0, 3, "Hello"));
        verifyNoInteractions(client, memberClient);
    }

    @Test
    void boundary_addMessageRejectsNonPositiveSenderIdBeforeCallingClient() {
        assertThrows(InvalidRequestException.class, () -> service.addMessage(11, 0, "Hello"));
        verifyNoInteractions(client, memberClient);
    }

    @Test
    void interface_addMessageRejectsNullContentBeforeCallingClient() {
        assertThrows(InvalidRequestException.class, () -> service.addMessage(11, 3, null));
        verifyNoInteractions(client);
    }

    @Test
    void boundary_addMessageRejectsBlankContent() {
        assertThrows(InvalidRequestException.class, () -> service.addMessage(11, 3, " "));
        verifyNoInteractions(client);
    }

    private static ConversationSummary summary(int id, int itemId, String itemName, int ownerId, int senderId) {
        return ConversationSummary.newBuilder()
                .setId(id)
                .setItemId(itemId)
                .setItemName(itemName)
                .setOwnerId(ownerId)
                .setSenderId(senderId)
                .build();
    }

    private static MemberResponse memberResponse(int id, String name) {
        return MemberResponse.newBuilder()
                .setMember(Member.newBuilder().setId(id).setMemberName(name))
                .build();
    }
}