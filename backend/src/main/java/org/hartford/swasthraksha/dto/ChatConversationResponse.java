package org.hartford.swasthraksha.dto;

public class ChatConversationResponse {

    private String reply;
    private ChatSession session;

    public ChatConversationResponse() {
    }

    public ChatConversationResponse(String reply, ChatSession session) {
        this.reply = reply;
        this.session = session;
    }

    public String getReply() {
        return reply;
    }

    public void setReply(String reply) {
        this.reply = reply;
    }

    public ChatSession getSession() {
        return session;
    }

    public void setSession(ChatSession session) {
        this.session = session;
    }
}
