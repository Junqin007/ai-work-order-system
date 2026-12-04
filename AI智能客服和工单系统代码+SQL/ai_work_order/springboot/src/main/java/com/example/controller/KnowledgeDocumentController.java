package com.example.controller;

import com.example.common.Result;
import com.example.common.auth.RequireRoles;
import com.example.entity.KnowledgeDocument;
import com.example.service.KnowledgeDocumentService;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/knowledgeDocument")
@RequireRoles("ADMIN")
public class KnowledgeDocumentController {

    @Resource
    private KnowledgeDocumentService knowledgeDocumentService;

    @PostMapping("/add")
    public Result add(@RequestBody KnowledgeDocument knowledgeDocument) {
        // 新增文档时，Controller 只负责接收前端 JSON。
        knowledgeDocumentService.add(knowledgeDocument);
        // 业务层没有抛异常，就返回统一成功结果。
        return Result.success();
    }

    @PutMapping("/update")
    public Result update(@RequestBody KnowledgeDocument knowledgeDocument) {
        // 编辑文档时，前端会把 id、标题、知识库、文件信息一起传进来。
        knowledgeDocumentService.updateById(knowledgeDocument);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Integer id) {
        knowledgeDocumentService.deleteById(id);
        return Result.success();
    }

    @DeleteMapping("/delete/batch")
    public Result delete(@RequestBody List<Integer> ids) {
        knowledgeDocumentService.deleteBatch(ids);
        return Result.success();
    }

    @GetMapping("/selectAll")
    public Result selectAll(KnowledgeDocument knowledgeDocument) {
        List<KnowledgeDocument> list = knowledgeDocumentService.selectAll(knowledgeDocument);
        return Result.success(list);
    }

    @GetMapping("/selectPage")
    public Result selectPage(KnowledgeDocument knowledgeDocument,
                             @RequestParam(defaultValue = "1") Integer pageNum,
                             @RequestParam(defaultValue = "10") Integer pageSize) {
        PageInfo<KnowledgeDocument> pageInfo = knowledgeDocumentService.selectPage(knowledgeDocument, pageNum, pageSize);
        return Result.success(pageInfo);
    }

    @PostMapping("/parse/{id}")
    public Result parse(@PathVariable Integer id) {
        // 根据文档 id 执行解析。
        KnowledgeDocument knowledgeDocument = knowledgeDocumentService.parseById(id);
        // 返回解析后的文档对象，里面包含 parsedText。
        return Result.success(knowledgeDocument);
    }
}
