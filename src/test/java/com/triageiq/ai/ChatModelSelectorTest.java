package com.triageiq.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;

class ChatModelSelectorTest {
    @Test
    void selectsConfiguredModelRegardlessOfCase() {
        ChatModel openAiModel = mock(ChatModel.class);
        ChatModel anthropicModel = mock(ChatModel.class);
        ChatModel ollamaModel = mock(ChatModel.class);
        ChatModelSelector selector = new ChatModelSelector(Map.of(
                "openAiChatModel", openAiModel,
                "anthropicChatModel", anthropicModel,
                "ollamaChatModel", ollamaModel), "AnThRoPiC",
                "gpt-4o-mini", "claude-test", "llama-test");

        assertThat(selector.getChatModel()).isSameAs(anthropicModel);
        assertThat(selector.getModelName()).isEqualTo("anthropic/claude-test");
    }

    @Test
    void rejectsUnsupportedProvider() {
        assertThatThrownBy(() -> new ChatModelSelector(
                Map.of(), "unknown", "gpt-4o-mini", "claude-test", "llama-test"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("triageiq.llm.provider");
    }

    @Test
    void reportsWhenConfiguredModelIsUnavailable() {
        assertThatThrownBy(() -> new ChatModelSelector(
                Map.of(), "ollama", "gpt-4o-mini", "claude-test", "llama-test"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ollamaChatModel");
    }
}
