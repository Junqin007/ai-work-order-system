package com.example.mapper;

import com.example.entity.CustomerChatMessage;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface CustomerChatMessageMapper {

    int insert(CustomerChatMessage customerChatMessage);

    // 查询某个会话下的全部消息，按 id 正序排列，保证聊天顺序从旧到新。
    @Select("select * from `customer_chat_message` where session_id = #{sessionId} order by id asc")
    List<CustomerChatMessage> selectBySessionId(Integer sessionId);

    @Select("select * from `customer_chat_message` where session_id = #{sessionId} order by id desc limit #{limit}")
    List<CustomerChatMessage> selectRecentBySessionId(@Param("sessionId") Integer sessionId, @Param("limit") Integer limit);

    void deleteBySessionId(Integer sessionId);
}
