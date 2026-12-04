package com.example.common.config;

import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Resource
    private JWTInterceptor jwtInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 默认拦截所有路径，让业务 Controller 统一经过 JWT 和角色校验。
        registry.addInterceptor(jwtInterceptor).addPathPatterns("/**")
                .excludePathPatterns("/")
                .excludePathPatterns(
                        // 登录和注册在获得 Token 之前必须允许匿名访问。
                        "/user/login",
                        "/user/register",
                        // 头像和文档 URL 由 img 或浏览器直接请求，无法自动携带 Axios 请求头。
                        "/files/download/**"
                );
    }

}
