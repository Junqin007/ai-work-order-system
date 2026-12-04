package com.example.mapper;

import com.example.entity.CustomerChatSource;

import java.util.List;

public interface CustomerChatSourceMapper {

    int insert(CustomerChatSource customerChatSource);

    // 查询某个会话下保存的所有 RAG 引用来源。
    List<CustomerChatSource> selectBySessionId(Integer sessionId);

    void deleteBySessionId(Integer sessionId);
}
