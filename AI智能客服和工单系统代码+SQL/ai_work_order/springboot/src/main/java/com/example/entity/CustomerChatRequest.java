package com.example.entity;

public class CustomerChatRequest {

    private Integer sessionId;
    private String question;
    private Integer chatModelConfigId;
    private Integer embeddingModelConfigId;
    private Integer topK;
    private Double similarityThreshold;

    public Integer getSessionId() {
        return sessionId;
    }

    public void setSessionId(Integer sessionId) {
        this.sessionId = sessionId;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public Integer getChatModelConfigId() {
        return chatModelConfigId;
    }

    public void setChatModelConfigId(Integer chatModelConfigId) {
        this.chatModelConfigId = chatModelConfigId;
    }

    public Integer getEmbeddingModelConfigId() {
        return embeddingModelConfigId;
    }

    public void setEmbeddingModelConfigId(Integer embeddingModelConfigId) {
        this.embeddingModelConfigId = embeddingModelConfigId;
    }

    public Integer getTopK() {
        return topK;
    }

    public void setTopK(Integer topK) {
        this.topK = topK;
    }

    public Double getSimilarityThreshold() {
        return similarityThreshold;
    }

    public void setSimilarityThreshold(Double similarityThreshold) {
        this.similarityThreshold = similarityThreshold;
    }
}
