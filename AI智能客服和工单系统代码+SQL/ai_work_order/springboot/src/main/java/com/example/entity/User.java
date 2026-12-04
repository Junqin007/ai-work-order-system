package com.example.entity;

import com.fasterxml.jackson.annotation.JsonProperty;

public class User {

    /** user 表主键，登录后也写入 JWT audience。 */
    private Integer id;
    /** 登录和注册页面提交的账号。 */
    private String username;
    /** 只接收请求中的原始密码，响应 JSON 不返回密码字段。 */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;
    /** 修改密码页面提交的新密码，不对应 user 表字段。 */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String newPassword;
    /** 页面展示的用户姓名，注册未填写时由 Service 使用账号补齐。 */
    private String name;
    /** 头像上传成功后保存的文件访问地址。 */
    private String avatar;
    /** ADMIN、USER 角色决定登录后的页面入口和接口权限。 */
    private String role;
    /** 个人资料页维护的联系电话。 */
    private String phone;
    /** 个人资料页维护的邮箱。 */
    private String email;
    /** 登录成功后生成并返回给前端保存的 JWT。 */
    private String token;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getNewPassword() {
        return newPassword;
    }

    public void setNewPassword(String newPassword) {
        this.newPassword = newPassword;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAvatar() {
        return avatar;
    }

    public void setAvatar(String avatar) {
        this.avatar = avatar;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }
}
