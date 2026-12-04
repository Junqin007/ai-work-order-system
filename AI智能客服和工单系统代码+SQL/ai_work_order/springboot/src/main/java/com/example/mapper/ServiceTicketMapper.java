package com.example.mapper;

import com.example.entity.ServiceTicket;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface ServiceTicketMapper {

    int insert(ServiceTicket serviceTicket);

    void updateById(ServiceTicket serviceTicket);

    void deleteById(Integer id);

    @Select("select * from `service_ticket` where id = #{id}")
    ServiceTicket selectById(Integer id);

    @Select("select count(*) from `service_ticket` where category_id = #{categoryId}")
    int countByCategoryId(Integer categoryId);

    List<ServiceTicket> selectAll(ServiceTicket serviceTicket);
}
