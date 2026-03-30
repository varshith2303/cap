package org.hartford.swasthraksha.controller;

import org.hartford.swasthraksha.dto.*;
import org.hartford.swasthraksha.model.Users;
import org.hartford.swasthraksha.repository.UserRepository;
import org.hartford.swasthraksha.service.ChatService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/chat")
public class ChatController {

    @Autowired
    private ChatService chatService;

    @Autowired
    private UserRepository userRepository;

    @PostMapping("/policy-conversation")
    public ResponseEntity<ChatConversationResponse> handlePolicyConversation(
            @RequestBody ChatConversationRequest request) {

        ChatSession session = (request != null && request.getSession() != null)
                ? request.getSession()
                : new ChatSession();

        String userMessage = (request != null) ? request.getUserMessage() : "";

        ChatResponse serviceResponse = chatService.handlePolicyConversation(session, userMessage);
        ChatConversationResponse response = new ChatConversationResponse(serviceResponse.getReply(), session);

        return ResponseEntity.ok(response);
    }

    @PostMapping("/message")
    public ResponseEntity<ChatResponse> processMessage(@RequestBody ChatRequest request, Authentication authentication) {
        Users user = userRepository.findByEmail(authentication.getName());
        if (user == null) {
            return ResponseEntity.badRequest().body(new ChatResponse("User profile not found."));
        }
        ChatResponse response = chatService.processMessage(request.getMessage(), user.getId());
        return ResponseEntity.ok(response);
    }
}
