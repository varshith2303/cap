package org.hartford.swasthraksha.dto;

public class ChatConversationRequest {

    private ChatSession session;
    private String userMessage;

    public ChatSession getSession() {
        return session;
    }

    public void setSession(ChatSession session) {
        this.session = session;
    }

    public String getUserMessage() {
        return userMessage;
    }

    public void setUserMessage(String userMessage) {
        this.userMessage = userMessage;
    }
}
