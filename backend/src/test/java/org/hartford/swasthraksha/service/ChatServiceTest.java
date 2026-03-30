package org.hartford.swasthraksha.service;

import org.hartford.swasthraksha.dto.ChatResponse;
import org.hartford.swasthraksha.dto.ChatSession;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock
    private VertexSearchService vertexSearchService;

    @Mock
    private LLMService llmService;

    @InjectMocks
    private ChatService chatService;

    @Test
    @DisplayName("handlePolicyConversation - when age missing and message has no number - should ask age")
    void handlePolicyConversation_whenAgeMissing_shouldAskAge() {
        ChatSession session = new ChatSession();

        ChatResponse response = chatService.handlePolicyConversation(session, "I need insurance");

        assertThat(response.getReply()).isEqualTo("What is your age?");
        assertThat(session.getAge()).isNull();
    }

    @Test
    @DisplayName("handlePolicyConversation - when age present in message - should capture age and ask disease")
    void handlePolicyConversation_whenAgeInMessage_shouldCaptureAgeAndAskDisease() {
        ChatSession session = new ChatSession();

        ChatResponse response = chatService.handlePolicyConversation(session, "I am 45 years old");

        assertThat(session.getAge()).isEqualTo(45);
        assertThat(response.getReply()).isEqualTo("Do you have any pre-existing conditions?");
    }

    @Test
    @DisplayName("handlePolicyConversation - when disease captured and coverage missing - should ask coverage")
    void handlePolicyConversation_whenDiseaseCaptured_shouldAskCoverage() {
        ChatSession session = new ChatSession();
        session.setAge(45);

        ChatResponse response = chatService.handlePolicyConversation(session, "Diabetes");

        assertThat(session.getDisease()).isEqualTo("Diabetes");
        assertThat(response.getReply()).isEqualTo("Do you need individual or family coverage?");
    }

    @Test
    @DisplayName("handlePolicyConversation - when coverage captured and budget missing - should ask budget")
    void handlePolicyConversation_whenCoverageCaptured_shouldAskBudget() {
        ChatSession session = new ChatSession();
        session.setAge(45);
        session.setDisease("Diabetes");

        ChatResponse response = chatService.handlePolicyConversation(session, "Family");

        assertThat(session.getCoverageType()).isEqualTo("Family");
        assertThat(response.getReply()).isEqualTo("What is your budget range?");
    }

    @Test
    @DisplayName("handlePolicyConversation - when final missing value provided - should generate recommendation")
    void handlePolicyConversation_whenAllCollected_shouldGenerateRecommendation() {
        ChatSession session = new ChatSession();
        session.setAge(45);
        session.setDisease("Diabetes");
        session.setCoverageType("Family");

        when(vertexSearchService.searchPolicies(anyString())).thenReturn("Policy A context");
        when(llmService.generate(anyString())).thenReturn("Top policies: A and C");

        ChatResponse response = chatService.handlePolicyConversation(session, "15000");

        assertThat(session.getBudget()).isEqualTo(15000.0);
        assertThat(response.getReply()).isEqualTo("Top policies: A and C");
        verify(vertexSearchService).searchPolicies(anyString());
        verify(llmService).generate(anyString());
    }

    @Test
    @DisplayName("generatePolicyRecommendation - when required field missing - should ask for missing field")
    void generatePolicyRecommendation_whenRequiredMissing_shouldReturnPrompt() {
        ChatSession session = new ChatSession();
        session.setAge(45);
        session.setDisease("Diabetes");

        ChatResponse response = chatService.generatePolicyRecommendation(session);

        assertThat(response.getReply()).isEqualTo("Please provide your coverage type to recommend policies.");
        verify(vertexSearchService, never()).searchPolicies(anyString());
        verify(llmService, never()).generate(anyString());
    }

    @Test
    @DisplayName("generatePolicyRecommendation - when disease missing - should use None in prompt")
    void generatePolicyRecommendation_whenDiseaseMissing_shouldUseNoneInPrompt() {
        ChatSession session = new ChatSession();
        session.setAge(30);
        session.setCoverageType("Individual");
        session.setBudget(12000.0);

        when(vertexSearchService.searchPolicies(anyString())).thenReturn("Policy context");
        when(llmService.generate(anyString())).thenReturn("Recommended policy output");

        ChatResponse response = chatService.generatePolicyRecommendation(session);

        assertThat(response.getReply()).isEqualTo("Recommended policy output");

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(llmService).generate(promptCaptor.capture());
        assertThat(promptCaptor.getValue()).contains("Disease: None");
        assertThat(promptCaptor.getValue()).contains("Coverage: Individual");
    }

    @Test
    @DisplayName("generatePolicyRecommendation - when vertex returns empty context - should still call llm")
    void generatePolicyRecommendation_whenContextEmpty_shouldStillCallLlm() {
        ChatSession session = new ChatSession();
        session.setAge(45);
        session.setDisease("Diabetes");
        session.setCoverageType("Family");
        session.setBudget(15000.0);

        when(vertexSearchService.searchPolicies(anyString())).thenReturn(" ");
        when(llmService.generate(anyString())).thenReturn("Fallback recommendation");

        ChatResponse response = chatService.generatePolicyRecommendation(session);

        assertThat(response.getReply()).isEqualTo("Fallback recommendation");
        verify(vertexSearchService).searchPolicies(anyString());
        verify(llmService).generate(anyString());
    }
}
