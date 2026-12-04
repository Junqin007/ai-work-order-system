package com.example.controller;

import com.example.common.Result;
import com.example.common.auth.RequireRoles;
import com.example.entity.ServiceTicket;
import com.example.entity.TicketReplyRequest;
import com.example.service.ServiceTicketService;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/serviceTicket")
@RequireRoles("ADMIN")
public class ServiceTicketController {

    @Resource
    private ServiceTicketService serviceTicketService;

    @PostMapping("/add")
    public Result add(@RequestBody ServiceTicket serviceTicket) {
        // 新增工单。
        serviceTicketService.add(serviceTicket);
        return Result.success();
    }

    @PutMapping("/update")
    public Result update(@RequestBody ServiceTicket serviceTicket) {
        // 更新工单。
        serviceTicketService.updateById(serviceTicket);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Integer id) {
        // 删除单个工单。
        serviceTicketService.deleteById(id);
        return Result.success();
    }

    @DeleteMapping("/delete/batch")
    public Result delete(@RequestBody List<Integer> ids) {
        // 删除多个工单。
        serviceTicketService.deleteBatch(ids);
        return Result.success();
    }

    @PostMapping("/classify/{id}")
    public Result classify(@PathVariable Integer id, @RequestParam Integer modelConfigId) {
        // 使用所选聊天模型识别分类和优先级。
        return Result.success(serviceTicketService.classifyByAi(id, modelConfigId));
    }

    @PostMapping("/replySuggest/{id}")
    public Result replySuggest(@PathVariable Integer id, @RequestBody TicketReplyRequest request) {
        // 使用聊天模型和向量模型生成 RAG 回复建议。
        // id 是工单 ID，request 中包含聊天模型、向量模型和检索参数。
        return Result.success(serviceTicketService.generateReplySuggestion(id, request));
    }

    @PutMapping("/handle")
    public Result handle(@RequestBody ServiceTicket serviceTicket) {
        // 保存客服处理结果。
        serviceTicketService.handle(serviceTicket);
        return Result.success();
    }

    @PostMapping("/qualityCheck/{id}")
    public Result qualityCheck(@PathVariable Integer id, @RequestParam Integer modelConfigId) {
        // id 是工单 ID，modelConfigId 是聊天模型配置 ID。
        return Result.success(serviceTicketService.qualityCheck(id, modelConfigId));
    }

    @GetMapping("/overview")
    public Result overview() {
        // 查询统计概览。
        return Result.success(serviceTicketService.overview());
    }

    @GetMapping("/selectPage")
    public Result selectPage(ServiceTicket serviceTicket,
                             @RequestParam(defaultValue = "1") Integer pageNum,
                             @RequestParam(defaultValue = "10") Integer pageSize) {
        // 根据筛选条件分页查询工单。
        PageInfo<ServiceTicket> pageInfo = serviceTicketService.selectPage(serviceTicket, pageNum, pageSize);
        return Result.success(pageInfo);
    }
}
