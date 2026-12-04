package com.example.service;

import cn.hutool.core.util.StrUtil;
import com.example.common.enums.ResultCodeEnum;
import com.example.entity.AiModelConfig;
import com.example.exception.CustomException;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiEmbeddingModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 根据数据库模型配置动态创建 LangChain4j 模型和 AI Service。 */
@Component
public class LangChain4jModelFactory {

    private static final Duration TIMEOUT = Duration.ofSeconds(90);
    private final Map<String, PromptAgent> agentCache = new ConcurrentHashMap<>();
    private final Map<String, StreamingChatModel> streamingChatModelCache = new ConcurrentHashMap<>();
    private final Map<String, EmbeddingModel> embeddingModelCache = new ConcurrentHashMap<>();

    public PromptAgent getPromptAgent(AiModelConfig config) {
        validate(config);
        return agentCache.computeIfAbsent(cacheKey(config), key ->
                AiServices.builder(PromptAgent.class)
                        .chatModel(buildChatModel(config))
                        .build());
    }

    public EmbeddingModel getEmbeddingModel(AiModelConfig config, Integer dimension) {
        validate(config);
        return embeddingModelCache.computeIfAbsent(cacheKey(config) + "|" + dimension,
                key -> buildEmbeddingModel(config, dimension));
    }

    public StreamingChatModel getStreamingChatModel(AiModelConfig config) {
        validate(config);
        return streamingChatModelCache.computeIfAbsent(cacheKey(config), key -> buildStreamingChatModel(config));
    }

    private ChatModel buildChatModel(AiModelConfig config) {
        return OpenAiChatModel.builder()
                .baseUrl(normalizeBaseUrl(config.getBaseUrl()))
                .apiKey(config.getApiKey())
                .modelName(config.getModelName())
                .temperature(0.2)
                .timeout(TIMEOUT)
                .maxRetries(1)
                .build();
    }

    private StreamingChatModel buildStreamingChatModel(AiModelConfig config) {
        return OpenAiStreamingChatModel.builder()
                .baseUrl(normalizeBaseUrl(config.getBaseUrl()))
                .apiKey(config.getApiKey())
                .modelName(config.getModelName())
                .temperature(0.2)
                .timeout(TIMEOUT)
                .build();
    }

    private EmbeddingModel buildEmbeddingModel(AiModelConfig config, Integer dimension) {
        OpenAiEmbeddingModel.OpenAiEmbeddingModelBuilder builder = OpenAiEmbeddingModel.builder()
                .baseUrl(normalizeBaseUrl(config.getBaseUrl()))
                .apiKey(config.getApiKey())
                .modelName(config.getModelName())
                .timeout(TIMEOUT)
                .maxRetries(1);
        if (dimension != null && dimension > 0) {
            builder.dimensions(dimension);
        }
        return builder.build();
    }

    private String normalizeBaseUrl(String rawUrl) {
        String value = StrUtil.removeSuffix(rawUrl.trim(), "/");
        try {
            URI uri = URI.create(value);
            if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    || StrUtil.isBlank(uri.getAuthority())) {
                throw new IllegalArgumentException();
            }
            return value;
        } catch (IllegalArgumentException e) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code,
                    "模型接口地址必须是有效的 HTTP/HTTPS 地址");
        }
    }

    private String cacheKey(AiModelConfig config) {
        return config.getBaseUrl() + "|" + config.getApiKey() + "|" + config.getModelName();
    }

    private void validate(AiModelConfig config) {
        if (config == null || StrUtil.hasBlank(config.getBaseUrl(), config.getApiKey(), config.getModelName())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code,
                    "模型配置不完整，请先补充接口地址、API Key 和模型名称");
        }
    }

    public interface PromptAgent {
        @SystemMessage("{{systemPrompt}}")
        @UserMessage("{{userPrompt}}")
        String generate(@V("systemPrompt") String systemPrompt, @V("userPrompt") String userPrompt);
    }
}
