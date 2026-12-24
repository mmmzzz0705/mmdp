package com.hmdp;

import com.hmdp.dto.UserDTO;
import com.hmdp.utils.AdminInterceptor;
import com.hmdp.utils.UserHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 角色权限回归：普通用户不能调管理接口，管理员放行；拦截器未登录 401、普通用户 403。
 */
@SpringBootTest
class RolePermissionTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    private MockMvc mockMvc;
    private String userToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        userToken = "test-user-" + UUID.randomUUID();
        adminToken = "test-admin-" + UUID.randomUUID();
        writeToken(userToken, 0);
        writeToken(adminToken, 2);
    }

    private void writeToken(String token, int role) {
        String key = "login:token:" + token;
        stringRedisTemplate.opsForHash().putAll(key, Map.of(
                "id", role == 0 ? "900001" : "900002",
                "nickName", role == 0 ? "普通用户" : "管理员",
                "icon", "",
                "role", String.valueOf(role)));
        stringRedisTemplate.expire(key, 5, TimeUnit.MINUTES);
    }

    @AfterEach
    void tearDown() {
        stringRedisTemplate.delete("login:token:" + userToken);
        stringRedisTemplate.delete("login:token:" + adminToken);
        UserHolder.removeUser();
    }

    @Test
    void interceptorDirectChecks() throws Exception {
        MockHttpServletResponse resp = new MockHttpServletResponse();
        UserHolder.removeUser();
        assertFalse(new AdminInterceptor().preHandle(new MockHttpServletRequest(), resp, null));
        assertEquals(401, resp.getStatus());

        UserDTO normal = new UserDTO();
        normal.setId(1L);
        normal.setRole(0);
        UserHolder.saveUser(normal);
        resp = new MockHttpServletResponse();
        assertFalse(new AdminInterceptor().preHandle(new MockHttpServletRequest(), resp, null));
        assertEquals(403, resp.getStatus());

        normal.setRole(2);
        assertTrue(new AdminInterceptor().preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), null));
    }

    @Test
    void normalUserCannotCallAdminApis() throws Exception {
        mockMvc.perform(post("/shop").header("authorization", userToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
        mockMvc.perform(put("/shop").header("authorization", userToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"id\":1}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/voucher/seckill").header("authorization", userToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminPassesRoleCheck() throws Exception {
        // 不存在的店铺：管理员能进入业务逻辑，返回业务失败而不是 403
        mockMvc.perform(put("/shop").header("authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"id\":999999999}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));
    }
}
