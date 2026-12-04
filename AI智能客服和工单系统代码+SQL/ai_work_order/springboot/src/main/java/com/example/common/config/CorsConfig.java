package com.example.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

/**
 * 跨域配置
 */
@Configuration
public class CorsConfig {

    @Bean
    public CorsFilter corsFilter() {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        CorsConfiguration corsConfiguration = new CorsConfiguration();

        // 允许开发环境中不同端口的 Vue 页面访问后端。
        corsConfiguration.addAllowedOrigin("*");

        // 允许 token 和 Content-Type 等业务请求头通过预检。
        corsConfiguration.addAllowedHeader("*");

        // 允许项目使用的 GET、POST、PUT 和 DELETE 等方法。
        corsConfiguration.addAllowedMethod("*");

        // 该跨域规则覆盖所有 Controller 路径。
        source.registerCorsConfiguration("/**", corsConfiguration);
        return new CorsFilter(source);
    }
}
