package com.example.controller;

import com.example.common.Result;
import com.example.entity.CustomerChatSession;
import com.example.service.CustomerChatSessionService;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/customerChatSession")
public class CustomerChatSessionController {

    @Resource
    private CustomerChatSessionService customerChatSessionService;

    @GetMapping("/selectPage")
    public Result selectPage(CustomerChatSession customerChatSession,
                             @RequestParam(defaultValue = "1") Integer pageNum,
                             @RequestParam(defaultValue = "10") Integer pageSize) {
        // 把查询条件和分页参数交给 Service。
        PageInfo<CustomerChatSession> pageInfo = customerChatSessionService.selectPage(customerChatSession, pageNum, pageSize);
        // 返回 PageInfo，前端使用 list 和 total。
        return Result.success(pageInfo);
    }

    @GetMapping("/detail/{id}")
    public Result detail(@PathVariable Integer id) {
        // 根据会话 ID 查询会话基础信息、消息列表和引用来源。
        return Result.success(customerChatSessionService.detail(id));
    }

    @PutMapping("/evaluate")
    public Result evaluate(@RequestBody CustomerChatSession customerChatSession) {
        // 请求体会被绑定到 CustomerChatSession 对象中。
        customerChatSessionService.evaluate(customerChatSession);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Integer id) {
        customerChatSessionService.deleteById(id);
        return Result.success();
    }
}
