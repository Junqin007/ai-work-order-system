package com.example.controller;

import com.example.common.Result;
import com.example.common.auth.RequireRoles;
import com.example.entity.KnowledgeSegment;
import com.example.entity.VectorizeRequest;
import com.example.service.KnowledgeSegmentService;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/knowledgeSegment")
@RequireRoles("ADMIN")
public class KnowledgeSegmentController {

    @Resource
    private KnowledgeSegmentService knowledgeSegmentService;

    @PostMapping("/generate/{documentId}")
    public Result generate(@PathVariable Integer documentId) {
        // 根据知识文档 id 生成知识片段。
        List<KnowledgeSegment> list = knowledgeSegmentService.generateByDocumentId(documentId);
        return Result.success(list);
    }

    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Integer id) {
        // 删除单个知识片段。
        knowledgeSegmentService.deleteById(id);
        return Result.success();
    }

    @DeleteMapping("/delete/batch")
    public Result delete(@RequestBody List<Integer> ids) {
        // 批量删除知识片段。
        knowledgeSegmentService.deleteBatch(ids);
        return Result.success();
    }

    @PostMapping("/vectorize/{id}")
    public Result vectorize(@PathVariable Integer id, @RequestParam Integer modelConfigId) {
        // 根据片段和模型配置生成向量并保存。
        // 单个知识片段向量化。
        knowledgeSegmentService.vectorizeById(id, modelConfigId);
        return Result.success();
    }

    @PostMapping("/vectorize/all")
    public Result vectorizeAll(@RequestBody VectorizeRequest request) {
        // 按当前筛选条件查询全部片段，不受表格分页勾选限制。
        int count = knowledgeSegmentService.vectorizeAll(request);
        return Result.success(count);
    }

    @GetMapping("/selectPage")
    public Result selectPage(KnowledgeSegment knowledgeSegment,
                             @RequestParam(defaultValue = "1") Integer pageNum,
                             @RequestParam(defaultValue = "10") Integer pageSize) {
        // 分页查询片段。
        PageInfo<KnowledgeSegment> pageInfo = knowledgeSegmentService.selectPage(knowledgeSegment, pageNum, pageSize);
        return Result.success(pageInfo);
    }
}
