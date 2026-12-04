package com.example.controller;

import com.example.common.Result;
import com.example.entity.CustomerChatRequest;
import com.example.entity.CustomerChatResponse;
import com.example.entity.User;
import com.example.service.CustomerChatService;
import com.example.utils.TokenUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/customerChat")
public class CustomerChatController {

    @Resource
    private CustomerChatService customerChatService;

    @PostMapping("/ask")
    public Result ask(@RequestBody CustomerChatRequest request) {
        // 接收前端问题、模型配置和 RAG 参数，交给业务层处理。
        return Result.success(customerChatService.ask(request));
    }

    @PostMapping(value = "/ask/stream", produces = "text/event-stream;charset=UTF-8")
    public SseEmitter askStream(@RequestBody CustomerChatRequest request, HttpServletResponse servletResponse) {
        // 关闭缓存和代理缓冲，否则内容会被攒着一次性下发，前端看不到逐字效果。
        servletResponse.setHeader("Cache-Control", "no-cache");
        servletResponse.setHeader("X-Accel-Buffering", "no");

        // 当前用户必须在 Web 线程里解析。下面的线程没有请求上下文，
        // 到那里再调用 TokenUtils.getCurrentUser() 是取不到用户的。
        User currentUser = TokenUtils.getCurrentUser();

        // SseEmitter 负责保持长连接，超时时间给足，等待模型生成完整回答。
        SseEmitter emitter = new SseEmitter(180000L);
        new Thread(() -> {
            try {
                // 先告诉前端正在检索，避免用户以为点了没反应。
                sendEvent(emitter, "progress", Map.of("text", "正在检索知识库..."));
                // 模型每吐出一段文本就通过 chunk 事件推给前端。
                CustomerChatResponse response = customerChatService.askStream(request, currentUser,
                        text -> sendChunk(emitter, text));
                sendEvent(emitter, "meta", Map.of(
                        "sessionId", response.getSessionId(),
                        "userMessageId", response.getUserMessageId(),
                        "assistantMessageId", response.getAssistantMessageId()
                ));
                // done 事件带上完整回答和引用来源。
                sendEvent(emitter, "done", response);
                emitter.complete();
            } catch (Exception e) {
                try {
                    sendEvent(emitter, "error", Map.of("message", e.getMessage() == null ? "AI回答生成失败" : e.getMessage()));
                } catch (Exception ignored) {
                }
                emitter.completeWithError(e);
            }
        }).start();
        return emitter;
    }

    private void sendChunk(SseEmitter emitter, String text) {
        try {
            sendEvent(emitter, "chunk", Map.of("text", text));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void sendEvent(SseEmitter emitter, String name, Object data) throws IOException {
        emitter.send(SseEmitter.event().name(name).data(data));
    }
}
