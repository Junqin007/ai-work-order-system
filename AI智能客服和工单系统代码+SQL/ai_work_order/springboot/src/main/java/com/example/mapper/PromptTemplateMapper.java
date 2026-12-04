package com.example.mapper;

import com.example.entity.PromptTemplate;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface PromptTemplateMapper {

    int insert(PromptTemplate promptTemplate);

    void updateById(PromptTemplate promptTemplate);

    void deleteById(Integer id);

    @Select("select * from `prompt_template` where code = #{code} and enabled = '是' limit 1")
    PromptTemplate selectEnabledByCode(String code);

    @Select("select * from `prompt_template` where code = #{code} limit 1")
    PromptTemplate selectByCode(String code);

    List<PromptTemplate> selectAll(PromptTemplate promptTemplate);
}
