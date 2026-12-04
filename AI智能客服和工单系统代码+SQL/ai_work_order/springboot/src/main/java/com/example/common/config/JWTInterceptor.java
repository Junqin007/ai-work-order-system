package com.example.common.config;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.example.common.Constants;
import com.example.common.auth.RequireRoles;
import com.example.common.enums.ResultCodeEnum;
import com.example.entity.User;
import com.example.exception.CustomException;
import com.example.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * JWT拦截器
 */
@Component
public class JWTInterceptor implements HandlerInterceptor {

    @Resource
    private UserService userService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // Axios 请求把 Token 放在请求头，文件链接等场景也允许使用同名查询参数。
        String token = request.getHeader(Constants.TOKEN);
        if (StrUtil.isBlank(token)) {
            token = request.getParameter(Constants.TOKEN);
        }
        // 没有 token 时，直接抛出无效 Token 异常
        if (StrUtil.isBlank(token)) {
            throw new CustomException(ResultCodeEnum.TOKEN_INVALID_ERROR);
        }
        User user = null;
        try {
            // 从 token 的 audience 中取出用户 ID
            String audience = JWT.decode(token).getAudience().get(0);
            // 根据用户 ID 查询数据库用户
            user = userService.selectById(Integer.valueOf(audience));
        } catch (Exception e) {
            throw new CustomException(ResultCodeEnum.TOKEN_CHECK_ERROR);
        }
        // Token 能解析但数据库没有该用户，也视为校验失败
        if (ObjectUtil.isNull(user)) {
            throw new CustomException(ResultCodeEnum.TOKEN_CHECK_ERROR);
        }
        try {
            // 使用用户密码作为签名密钥，重新校验 Token
            JWTVerifier jwtVerifier = JWT.require(Algorithm.HMAC256(user.getPassword())).build();

            // 验证 token
            jwtVerifier.verify(token);
        } catch (JWTVerificationException e) {
            throw new CustomException(ResultCodeEnum.TOKEN_CHECK_ERROR);
        }
        // Token 通过后继续检查 Controller 或方法声明的角色范围。
        verifyRole(handler, user);
        return true;
    }

    private void verifyRole(Object handler, User user) {
        // 静态资源等非 Controller 方法不参与角色注解判断。
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return;
        }
        // 方法注解优先于类注解，允许单个接口覆盖 Controller 的默认角色范围。
        RequireRoles requireRoles = handlerMethod.getMethodAnnotation(RequireRoles.class);
        if (requireRoles == null) {
            requireRoles = handlerMethod.getBeanType().getAnnotation(RequireRoles.class);
        }
        if (requireRoles == null) {
            return;
        }
        for (String role : requireRoles.value()) {
            if (role.equals(user.getRole())) {
                return;
            }
        }
        throw new CustomException(ResultCodeEnum.NO_AUTH_ERROR);
    }

}
