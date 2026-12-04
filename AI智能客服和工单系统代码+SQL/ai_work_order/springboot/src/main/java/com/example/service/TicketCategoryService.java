package com.example.service;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.StrUtil;
import com.example.common.enums.ResultCodeEnum;
import com.example.entity.TicketCategory;
import com.example.exception.CustomException;
import com.example.mapper.ServiceTicketMapper;
import com.example.mapper.TicketCategoryMapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TicketCategoryService {

    @Resource
    private TicketCategoryMapper ticketCategoryMapper;
    @Resource
    private ServiceTicketMapper serviceTicketMapper;

    public void add(TicketCategory ticketCategory) {
        validate(ticketCategory);
        if (StrUtil.isBlank(ticketCategory.getStatus())) {
            ticketCategory.setStatus("启用");
        }
        if (ticketCategory.getSortNo() == null) {
            ticketCategory.setSortNo(1);
        }
        String now = DateUtil.now();
        ticketCategory.setCreateTime(now);
        ticketCategory.setUpdateTime(now);
        ticketCategoryMapper.insert(ticketCategory);
    }

    public void updateById(TicketCategory ticketCategory) {
        validate(ticketCategory);
        ticketCategory.setUpdateTime(DateUtil.now());
        ticketCategoryMapper.updateById(ticketCategory);
    }

    public void deleteById(Integer id) {
        if (serviceTicketMapper.countByCategoryId(id) > 0) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "分类已被工单使用，不能删除");
        }
        ticketCategoryMapper.deleteById(id);
    }

    public void deleteBatch(List<Integer> ids) {
        for (Integer id : ids) {
            deleteById(id);
        }
    }

    public List<TicketCategory> selectAll(TicketCategory ticketCategory) {
        return ticketCategoryMapper.selectAll(ticketCategory);
    }

    public PageInfo<TicketCategory> selectPage(TicketCategory ticketCategory, Integer pageNum, Integer pageSize) {
        PageHelper.startPage(pageNum, pageSize);
        List<TicketCategory> list = ticketCategoryMapper.selectAll(ticketCategory);
        return PageInfo.of(list);
    }

    private void validate(TicketCategory ticketCategory) {
        if (ticketCategory == null || StrUtil.isBlank(ticketCategory.getName())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "分类名称不能为空");
        }
    }
}
