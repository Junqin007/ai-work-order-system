package com.example.controller;

import com.example.common.Result;
import com.example.common.auth.RequireRoles;
import com.example.entity.User;
import com.example.service.UserService;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 前端请求接口
 */
@RestController
@RequestMapping("/user")
public class UserController {

    @Resource
    private UserService userService;

    /**
     * 新增
     */
    @PostMapping("/add")
    @RequireRoles("ADMIN")
    public Result add(@RequestBody User user) {
        // 前端弹窗提交的 data.form 会进入这里
        userService.add(user);
        return Result.success();
    }

    /**
     * 修改
     */
    @PutMapping("/update")
    public Result update(@RequestBody User user) {
        // 编辑用户时必须带上 id
        userService.updateById(user);
        return Result.success();
    }

    /**
     * 单个删除
     */
    @DeleteMapping("/delete/{id}")
    @RequireRoles("ADMIN")
    public Result delete(@PathVariable Integer id) {
        // id 来自路径参数
        userService.deleteById(id);
        return Result.success();
    }

    /**
     * 批量删除
     */
    @DeleteMapping("/delete/batch")
    @RequireRoles("ADMIN")
    public Result delete(@RequestBody List<Integer> ids) {
        // ids 是前端传来的用户 ID 数组
        userService.deleteBatch(ids);
        return Result.success();
    }

    /**
     * 查询所有
     */
    @GetMapping("/selectAll")
    @RequireRoles("ADMIN")
    public Result selectAll(User user) {
        List<User> list = userService.selectAll(user);
        return Result.success(list);
    }

    /**
     * 分页查询
     */
    @GetMapping("/selectPage")
    @RequireRoles("ADMIN")
    public Result selectPage(User user,
                             @RequestParam(defaultValue = "1") Integer pageNum,
                             @RequestParam(defaultValue = "10") Integer pageSize) {
        // user.name 接收前端传来的姓名查询条件
        PageInfo<User> pageInfo = userService.selectPage(user, pageNum, pageSize);
        return Result.success(pageInfo);
    }

    /**
     * 登录
     */
    @PostMapping("/login")
    public Result login(@RequestBody User user) {
        // @RequestBody 接收登录页提交的 username 和 password。
        User loginAccount = userService.login(user);
        // 返回的用户对象包含 token，password 受 WRITE_ONLY 控制不会进入响应 JSON。
        return Result.success(loginAccount);
    }

    /**
     * 注册
     */
    @PostMapping("/register")
    public Result register(@RequestBody User account) {
        // @RequestBody 接收注册页提交的 username、password 和仅供前端校验的 confirmPassword。
        // 新建受控对象，避免客户端给普通注册请求写入角色和资料字段。
        User user = new User();
        // 账号和原始密码交给 Service 完成查重、校验与加密。
        user.setUsername(account.getUsername());
        user.setPassword(account.getPassword());
        // 自助注册固定创建普通客户账号。
        user.setRole("USER");
        // 复用新增逻辑写入 user 表。
        userService.add(user);
        return Result.success();
    }

    /**
     * 修改密码
     */
    @PutMapping("/updatePassword")
    public Result updatePassword(@RequestBody User user) {
        // password 和 newPassword 来自修改密码表单，用户身份从 Token 获取。
        userService.updatePassword(user);
        return Result.success();
    }

}
