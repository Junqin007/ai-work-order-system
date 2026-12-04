package com.example.controller;

import com.example.common.Result;
import com.example.common.auth.RequireRoles;
import com.example.entity.ServiceTicket;
import com.example.entity.TicketCategory;
import com.example.service.ServiceTicketService;
import com.example.service.TicketCategoryService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/customerTicket")
@RequireRoles("USER")
public class CustomerTicketController {
    @Resource private ServiceTicketService serviceTicketService;
    @Resource private TicketCategoryService ticketCategoryService;

    @PostMapping("/add")
    public Result add(@RequestBody ServiceTicket ticket) {
        serviceTicketService.addByCustomer(ticket);
        return Result.success();
    }

    @GetMapping("/selectPage")
    public Result selectPage(ServiceTicket ticket, @RequestParam(defaultValue = "1") Integer pageNum,
                             @RequestParam(defaultValue = "10") Integer pageSize) {
        return Result.success(serviceTicketService.selectCustomerPage(ticket, pageNum, pageSize));
    }

    @GetMapping("/categories")
    public Result categories() {
        TicketCategory query = new TicketCategory();
        query.setStatus("启用");
        return Result.success(ticketCategoryService.selectAll(query));
    }

    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Integer id) {
        serviceTicketService.deleteByCustomer(id);
        return Result.success();
    }
}
