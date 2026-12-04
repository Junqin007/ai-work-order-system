package com.example.controller;

import com.example.common.Result;
import com.example.common.auth.RequireRoles;
import com.example.entity.KnowledgeBase;
import com.example.service.KnowledgeBaseService;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/knowledgeBase")
@RequireRoles("ADMIN")
public class KnowledgeBaseController {

    @Resource
    private KnowledgeBaseService knowledgeBaseService;

    @PostMapping("/add")
    public Result add(@RequestBody KnowledgeBase knowledgeBase) {
        knowledgeBaseService.add(knowledgeBase);
        return Result.success();
    }

    @PutMapping("/update")
    public Result update(@RequestBody KnowledgeBase knowledgeBase) {
        knowledgeBaseService.updateById(knowledgeBase);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Integer id) {
        knowledgeBaseService.deleteById(id);
        return Result.success();
    }

    @DeleteMapping("/delete/batch")
    public Result delete(@RequestBody List<Integer> ids) {
        knowledgeBaseService.deleteBatch(ids);
        return Result.success();
    }

    @GetMapping("/selectAll")
    public Result selectAll(KnowledgeBase knowledgeBase) {
        List<KnowledgeBase> list = knowledgeBaseService.selectAll(knowledgeBase);
        return Result.success(list);
    }

    @GetMapping("/selectPage")
    public Result selectPage(KnowledgeBase knowledgeBase,
                             @RequestParam(defaultValue = "1") Integer pageNum,
                             @RequestParam(defaultValue = "10") Integer pageSize) {
        PageInfo<KnowledgeBase> pageInfo = knowledgeBaseService.selectPage(knowledgeBase, pageNum, pageSize);
        return Result.success(pageInfo);
    }
}
