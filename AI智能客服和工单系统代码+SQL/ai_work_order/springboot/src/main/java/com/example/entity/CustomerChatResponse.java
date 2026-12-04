package com.example.entity;

import java.util.List;

public class CustomerChatResponse {

    private Integer sessionId;
    private Integer userMessageId;
    private Integer assistantMessageId;
    private String answer;
    private List<KnowledgeSource> sources;

    public Integer getSessionId() {
        return sessionId;
    }

    public void setSessionId(Integer sessionId) {
        this.sessionId = sessionId;
    }

    public Integer getUserMessageId() {
        return userMessageId;
    }

    public void setUserMessageId(Integer userMessageId) {
        this.userMessageId = userMessageId;
    }

    public Integer getAssistantMessageId() {
        return assistantMessageId;
    }

    public void setAssistantMessageId(Integer assistantMessageId) {
        this.assistantMessageId = assistantMessageId;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public List<KnowledgeSource> getSources() {
        return sources;
    }

    public void setSources(List<KnowledgeSource> sources) {
        this.sources = sources;
    }
}
