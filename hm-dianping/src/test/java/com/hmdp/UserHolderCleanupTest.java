package com.hmdp;

import com.hmdp.dto.UserDTO;
import com.hmdp.utils.LoginInterceptor;
import com.hmdp.utils.RefreshTokenInterceptor;
import com.hmdp.utils.UserHolder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 回归测试：Tomcat 线程复用时，请求结束必须清理 ThreadLocal，
 * 否则无 token 的请求会读到上一个用户的登录态（越权）。
 */
class UserHolderCleanupTest {

    @BeforeEach
    void clear() {
        UserHolder.removeUser();
    }

    @Test
    void refreshTokenInterceptorClearsUserAfterCompletion() throws Exception {
        UserDTO user = new UserDTO();
        user.setId(1L);
        UserHolder.saveUser(user);
        assertNotNull(UserHolder.getUser());

        new RefreshTokenInterceptor(null).afterCompletion(null, null, null, null);

        assertNull(UserHolder.getUser());
    }

    @Test
    void loginInterceptorClearsUserAfterCompletion() throws Exception {
        UserDTO user = new UserDTO();
        user.setId(2L);
        UserHolder.saveUser(user);
        assertNotNull(UserHolder.getUser());

        new LoginInterceptor().afterCompletion(null, null, null, null);

        assertNull(UserHolder.getUser());
    }
}
