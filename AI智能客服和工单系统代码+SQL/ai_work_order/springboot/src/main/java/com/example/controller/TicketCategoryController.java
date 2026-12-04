package com.example.controller;

import com.example.common.Result;
import com.example.common.auth.RequireRoles;
import com.example.entity.TicketCategory;
import com.example.service.TicketCategoryService;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/ticketCategory")
@RequireRoles("ADMIN")
public class TicketCategoryController {

    @Resource
    private TicketCategoryService ticketCategoryService;

    @PostMapping("/add")
    @RequireRoles("ADMIN")
    public Result add(@RequestBody TicketCategory ticketCategory) {
        // 新增工单分类。
        ticketCategoryService.add(ticketCategory);
        return Result.success();
    }

    @PutMapping("/update")
    @RequireRoles("ADMIN")
    public Result update(@RequestBody TicketCategory ticketCategory) {
        // 根据 id 更新工单分类。
        ticketCategoryService.updateById(ticketCategory);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    @RequireRoles("ADMIN")
    public Result delete(@PathVariable Integer id) {
        // 删除单个分类。
        ticketCategoryService.deleteById(id);
        return Result.success();
    }

    @DeleteMapping("/delete/batch")
    @RequireRoles("ADMIN")
    public Result delete(@RequestBody List<Integer> ids) {
        // 删除多个分类。
        ticketCategoryService.deleteBatch(ids);
        return Result.success();
    }

    @GetMapping("/selectAll")
    public Result selectAll(TicketCategory ticketCategory) {
        // 查询全部分类，工单页面加载启用分类时会调用。
        return Result.success(ticketCategoryService.selectAll(ticketCategory));
    }

    @GetMapping("/selectPage")
    public Result selectPage(TicketCategory ticketCategory,
                             @RequestParam(defaultValue = "1") Integer pageNum,
                             @RequestParam(defaultValue = "10") Integer pageSize) {
        // 分页查询分类。
        PageInfo<TicketCategory> pageInfo = ticketCategoryService.selectPage(ticketCategory, pageNum, pageSize);
        return Result.success(pageInfo);
    }
}
