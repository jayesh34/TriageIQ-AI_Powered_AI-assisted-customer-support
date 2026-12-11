package com.triageiq.ai;

import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ChatModelSelector {
    private final ChatModel chatModel;
    private final String modelName;

    @Autowired
    public ChatModelSelector(Map<String, ChatModel> chatModels,
                             @Value("${triageiq.llm.provider:openai}") String provider,
                             @Value("${spring.ai.openai.chat.options.model:gpt-4o-mini}")
                             String openAiModel,
                             @Value("${spring.ai.anthropic.chat.options.model:claude-3-5-sonnet-latest}")
                             String anthropicModel,
                             @Value("${spring.ai.ollama.chat.options.model:llama3.1}")
                             String ollamaModel) {
        String beanName = switch (provider.trim().toLowerCase(Locale.ROOT)) {
            case "openai" -> "openAiChatModel";
            case "anthropic" -> "anthropicChatModel";
            case "ollama" -> "ollamaChatModel";
            default -> throw new IllegalArgumentException(
                    "Unsupported triageiq.llm.provider '%s'; expected openai, anthropic, or ollama."
                            .formatted(provider));
        };

        this.chatModel = chatModels.get(beanName);
        if (chatModel == null) {
            throw new IllegalStateException(
                    "No ChatModel bean named '%s' is available for triageiq.llm.provider '%s'."
                            .formatted(beanName, provider));
        }
        this.modelName = switch (provider.trim().toLowerCase(Locale.ROOT)) {
            case "openai" -> "openai/" + openAiModel;
            case "anthropic" -> "anthropic/" + anthropicModel;
            case "ollama" -> "ollama/" + ollamaModel;
            default -> throw new IllegalArgumentException(
                    "Unsupported triageiq.llm.provider '%s'; expected openai, anthropic, or ollama."
                            .formatted(provider));
        };
    }

    public ChatModelSelector(Map<String, ChatModel> chatModels, String provider) {
        this(chatModels, provider, "gpt-4o-mini",
                "claude-3-5-sonnet-latest", "llama3.1");
    }

    public ChatModel getChatModel() {
        return chatModel;
    }

    public String getModelName() {
        return modelName;
    }
}
