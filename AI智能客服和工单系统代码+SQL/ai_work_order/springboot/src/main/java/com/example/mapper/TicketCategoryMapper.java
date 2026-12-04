package com.example.mapper;

import com.example.entity.TicketCategory;
import java.util.List;

public interface TicketCategoryMapper {

    int insert(TicketCategory ticketCategory);

    void updateById(TicketCategory ticketCategory);

    void deleteById(Integer id);

    // 按条件查询分类列表。
    // 根据 id 查询分类。
    List<TicketCategory> selectAll(TicketCategory ticketCategory);
}
