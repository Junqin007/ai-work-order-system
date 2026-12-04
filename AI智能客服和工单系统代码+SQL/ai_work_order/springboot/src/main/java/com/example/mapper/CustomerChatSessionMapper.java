package com.example.mapper;

import com.example.entity.CustomerChatSession;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface CustomerChatSessionMapper {

    int insert(CustomerChatSession customerChatSession);

    // 按 id 更新会话。
    void updateById(CustomerChatSession customerChatSession);

    void deleteById(Integer id);

    // 根据主键查询会话。
    @Select("select * from `customer_chat_session` where id = #{id}")
    CustomerChatSession selectById(Integer id);

    // 根据筛选条件查询会话列表。
    List<CustomerChatSession> selectAll(CustomerChatSession customerChatSession);
}
