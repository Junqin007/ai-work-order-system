package com.example.controller;

import com.example.common.Result;
import com.example.common.auth.RequireRoles;
import com.example.entity.PromptTemplate;
import com.example.service.PromptTemplateService;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/promptTemplate")
@RequireRoles("ADMIN")
public class PromptTemplateController {

    @Resource
    private PromptTemplateService promptTemplateService;

    @PostMapping("/add")
    public Result add(@RequestBody PromptTemplate promptTemplate) {
        // 新增 Prompt 模板，模板编码会在 Service 中校验唯一性。
        promptTemplateService.add(promptTemplate);
        return Result.success();
    }

    @PutMapping("/update")
    public Result update(@RequestBody PromptTemplate promptTemplate) {
        // 更新模板内容及启用状态，供对应 AI 场景后续调用。
        promptTemplateService.updateById(promptTemplate);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Integer id) {
        // 删除指定模板记录。
        promptTemplateService.deleteById(id);
        return Result.success();
    }

    @DeleteMapping("/delete/batch")
    public Result delete(@RequestBody List<Integer> ids) {
        // 批量删除页面勾选的模板记录。
        promptTemplateService.deleteBatch(ids);
        return Result.success();
    }

    @GetMapping("/selectPage")
    public Result selectPage(PromptTemplate promptTemplate,
                             @RequestParam(defaultValue = "1") Integer pageNum,
                             @RequestParam(defaultValue = "10") Integer pageSize) {
        // 按模板名称、编码、场景和状态分页查询，结果返回管理端表格。
        PageInfo<PromptTemplate> pageInfo = promptTemplateService.selectPage(promptTemplate, pageNum, pageSize);
        return Result.success(pageInfo);
    }
}
