package com.example.entity;

public class TicketReplyRequest {

    private Integer chatModelConfigId;
    // 向量模型配置 ID。
    private Integer embeddingModelConfigId;
    private Integer topK;
    private Double similarityThreshold;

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
