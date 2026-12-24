package com.hmdp.utils;

import com.hmdp.dto.UserDTO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

/**
 * 管理接口鉴权：商户/管理员（role >= 1）才能调用。
 * 必须在 LoginInterceptor 之后执行（order 更大），未登录请求已由 LoginInterceptor 返回 401。
 */
public class AdminInterceptor implements HandlerInterceptor {

    public static final int ROLE_USER = 0;
    public static final int ROLE_MERCHANT = 1;
    public static final int ROLE_ADMIN = 2;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return false;
        }
        Integer role = user.getRole();
        if (role == null || role < ROLE_MERCHANT) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getOutputStream().write(
                    "{\"success\":false,\"errorMsg\":\"无权限操作\",\"data\":null}".getBytes(StandardCharsets.UTF_8));
            return false;
        }
        return true;
    }
}
