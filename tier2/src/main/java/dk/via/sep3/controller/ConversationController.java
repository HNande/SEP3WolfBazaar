package dk.via.sep3.controller;

import dk.via.sep3.dto.ConversationSummaryResponseDTO;
import dk.via.sep3.dto.MessageResponseDTO;
import dk.via.sep3.dto.SendMessageJsonDTO;
import dk.via.sep3.dto.StartConversationJsonDTO;
import dk.via.sep3.service.ConversationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/conversation")
public class ConversationController {

    private final ConversationService conversationService;

    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @GetMapping
    public List<ConversationSummaryResponseDTO> getConversations(@RequestParam int memberId) {
        return conversationService.getConversationSummaryList(memberId);
    }

    @PostMapping
    public ConversationSummaryResponseDTO getOrCreateConversation(@Valid @RequestBody StartConversationJsonDTO form) {
        return conversationService.getOrCreateConversation(form.itemId(), form.ownerId(), form.buyerId());
    }

    @GetMapping("/{id}/messages")
    public List<MessageResponseDTO> getMessages(@PathVariable int id) {
        return conversationService.getConversation(id).messages();
    }

    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponseDTO addMessage(@PathVariable int id, @Valid @RequestBody SendMessageJsonDTO form) {
        return conversationService.addMessage(id, form.senderId(), form.content());
    }
}