package com.example.controller;

import com.example.common.Result;
import com.example.common.auth.RequireRoles;
import com.example.entity.AiModelConfig;
import com.example.service.AiModelConfigService;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/aiModelConfig")
public class AiModelConfigController {

    @Resource
    private AiModelConfigService aiModelConfigService;

    @PostMapping("/add")
    @RequireRoles("ADMIN")
    public Result add(@RequestBody AiModelConfig aiModelConfig) {
        // 新增模型配置。
        aiModelConfigService.add(aiModelConfig);
        return Result.success();
    }

    @PutMapping("/update")
    @RequireRoles("ADMIN")
    public Result update(@RequestBody AiModelConfig aiModelConfig) {
        // 更新模型配置。
        aiModelConfigService.updateById(aiModelConfig);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    @RequireRoles("ADMIN")
    public Result delete(@PathVariable Integer id) {
        // 删除单个模型配置。
        aiModelConfigService.deleteById(id);
        return Result.success();
    }

    @DeleteMapping("/delete/batch")
    @RequireRoles("ADMIN")
    public Result delete(@RequestBody List<Integer> ids) {
        // 批量删除模型配置。
        aiModelConfigService.deleteBatch(ids);
        return Result.success();
    }

    @GetMapping("/selectAll")
    @RequireRoles("ADMIN")
    public Result selectAll(AiModelConfig aiModelConfig) {
        List<AiModelConfig> list = aiModelConfigService.selectAll(aiModelConfig);
        return Result.success(list);
    }

    @GetMapping("/selectPage")
    @RequireRoles("ADMIN")
    public Result selectPage(AiModelConfig aiModelConfig,
                             @RequestParam(defaultValue = "1") Integer pageNum,
                             @RequestParam(defaultValue = "10") Integer pageSize) {
        // 分页查询模型配置。
        PageInfo<AiModelConfig> pageInfo = aiModelConfigService.selectPage(aiModelConfig, pageNum, pageSize);
        return Result.success(pageInfo);
    }

    @GetMapping("/options")
    @RequireRoles("ADMIN")
    public Result options(AiModelConfig aiModelConfig) {
        return Result.success(aiModelConfigService.selectOptions(aiModelConfig));
    }
}
