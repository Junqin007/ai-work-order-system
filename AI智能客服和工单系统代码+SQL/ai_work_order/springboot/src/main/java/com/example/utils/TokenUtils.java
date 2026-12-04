package com.example.utils;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.StrUtil;
import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.example.common.Constants;
import com.example.entity.User;
import com.example.service.UserService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Date;

/**
 * Token工具类
 */
@Component
public class TokenUtils {
    private static final Logger log = LoggerFactory.getLogger(TokenUtils.class);

    @Resource
    private UserService userService;

    private static UserService staticUserService;

    @PostConstruct
    public void init() {
        staticUserService = userService;
    }

    /**
     * 生成JWT token
     */
    public static String createToken(String data, String sign) {
        // audience 保存用户 ID，拦截器使用该 ID 查询当前用户。
        // Token 有效期为一天，过期后前端需要重新登录。
        return JWT.create().withAudience(data)
                .withExpiresAt(DateUtil.offsetDay(new Date(), 1))
                .sign(Algorithm.HMAC256(sign));
    }

    /**
     * 获取当前登录的用户
     */
    public static User getCurrentUser() {
        try {
            // 业务 Service 调用本方法时，从当前线程绑定的请求上下文取得请求对象。
            HttpServletRequest request = ((ServletRequestAttributes) RequestContextHolder.getRequestAttributes()).getRequest();
            // Axios 业务请求默认把 JWT 放在 token 请求头。
            String token = request.getHeader(Constants.TOKEN);
            // 请求头为空时读取同名查询参数，与 JWTInterceptor 的取值规则保持一致。
            if (StrUtil.isBlank(token)) {
                token = request.getParameter(Constants.TOKEN);
            }
            // audience 保存登录用户 ID，不包含角色或其他可变资料。
            String audience = JWT.decode(token).getAudience().get(0);
            Integer userId = Integer.valueOf(audience);
            // 根据 ID 读取 user 表最新资料和角色，供权限与数据归属判断使用。
            return staticUserService.selectById(userId);

        } catch (Exception e) {
            log.error("获取当前登录用户出错", e);
        }
        return null;
    }

}
