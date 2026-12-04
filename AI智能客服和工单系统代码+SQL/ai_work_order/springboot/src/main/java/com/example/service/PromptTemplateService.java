package com.example.service;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.ObjectUtil;
import com.example.common.enums.ResultCodeEnum;
import com.example.entity.PromptTemplate;
import com.example.exception.CustomException;
import com.example.mapper.PromptTemplateMapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PromptTemplateService {

    @Resource
    private PromptTemplateMapper promptTemplateMapper;

    public void add(PromptTemplate promptTemplate) {
        // 模板名称和编码不能为空。
        if (ObjectUtil.isEmpty(promptTemplate.getName()) || ObjectUtil.isEmpty(promptTemplate.getCode())) {
            throw new CustomException(ResultCodeEnum.PARAM_LOST_ERROR);
        }
        // 模板编码用于 AI 场景精确查找，必须保持唯一。
        if (promptTemplateMapper.selectByCode(promptTemplate.getCode()) != null) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "Prompt模板编码已存在");
        }
        // 没传启用状态时默认启用。
        if (ObjectUtil.isEmpty(promptTemplate.getEnabled())) {
            promptTemplate.setEnabled("是");
        }
        String now = DateUtil.now();
        // 创建时间和更新时间一并落库，供管理端展示和后续审计。
        promptTemplate.setCreateTime(now);
        promptTemplate.setUpdateTime(now);
        promptTemplateMapper.insert(promptTemplate);
    }

    public void updateById(PromptTemplate promptTemplate) {
        // 编辑时排除当前记录后校验编码重复。
        PromptTemplate existing = promptTemplateMapper.selectByCode(promptTemplate.getCode());
        if (existing != null && !existing.getId().equals(promptTemplate.getId())) {
            throw new CustomException(ResultCodeEnum.PARAM_ERROR.code, "Prompt模板编码已存在");
        }
        // 编辑模板时刷新更新时间，管理端重新查询后可看到最新变更时间。
        promptTemplate.setUpdateTime(DateUtil.now());
        promptTemplateMapper.updateById(promptTemplate);
    }

    public void deleteById(Integer id) {
        promptTemplateMapper.deleteById(id);
    }

    public void deleteBatch(List<Integer> ids) {
        for (Integer id : ids) {
            promptTemplateMapper.deleteById(id);
        }
    }

    public PageInfo<PromptTemplate> selectPage(PromptTemplate promptTemplate, Integer pageNum, Integer pageSize) {
        // 根据模板名称、编码、场景、状态查询。
        PageHelper.startPage(pageNum, pageSize);
        List<PromptTemplate> list = promptTemplateMapper.selectAll(promptTemplate);
        return PageInfo.of(list);
    }
}
