package com.example.service;

import com.example.entity.AiModelConfig;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LangChain4jModelFactoryTest {

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void shouldCallOpenAiCompatibleChatAndEmbeddingEndpoints() throws Exception {
        AtomicReference<String> chatRequest = new AtomicReference<>();
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            chatRequest.set(readBody(exchange));
            respond(exchange, """
                    {"id":"chat-1","object":"chat.completion","created":1,"model":"demo-chat",
                     "choices":[{"index":0,"message":{"role":"assistant","content":"测试回答"},"finish_reason":"stop"}],
                     "usage":{"prompt_tokens":1,"completion_tokens":1,"total_tokens":2}}
                    """);
        });
        server.createContext("/v1/embeddings", exchange -> respond(exchange, """
                {"object":"list","data":[{"object":"embedding","index":0,"embedding":[0.1,0.2,0.3]}],
                 "model":"demo-embedding","usage":{"prompt_tokens":1,"total_tokens":1}}
                """));
        server.start();

        LangChain4jModelFactory factory = new LangChain4jModelFactory();
        String baseUrl = "http://localhost:" + server.getAddress().getPort() + "/v1";

        String answer = factory.getPromptAgent(config(baseUrl, "demo-chat"))
                .generate("只回答资料中的内容", "用户问题");
        float[] vector = factory.getEmbeddingModel(config(baseUrl, "demo-embedding"), 3)
                .embed("向量内容").content().vector();

        assertEquals("测试回答", answer);
        assertEquals(3, vector.length);
        assertTrue(chatRequest.get().contains("只回答资料中的内容"));
        assertTrue(chatRequest.get().contains("用户问题"));
    }

    private AiModelConfig config(String baseUrl, String modelName) {
        AiModelConfig config = new AiModelConfig();
        config.setBaseUrl(baseUrl);
        config.setApiKey("test-key");
        config.setModelName(modelName);
        return config;
    }

    private String readBody(HttpExchange exchange) throws IOException {
        return new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private void respond(HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
