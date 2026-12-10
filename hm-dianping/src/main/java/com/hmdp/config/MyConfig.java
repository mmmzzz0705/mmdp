package com.hmdp.config;

import com.hmdp.utils.LoginInterceptor;
import com.hmdp.utils.RefreshTokenInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.annotation.Resource;

@Configuration
public class MyConfig implements WebMvcConfigurer {
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // Spring 6+ 使用 PathPatternParser，排除路径必须带前导斜杠。
        // 这里只放行"查询类"接口；所有写接口（/shop、/voucher、/upload、/voucher-order 等）
        // 一律走登录拦截，避免未登录调用管理接口或触发 NPE。
        registry.addInterceptor(new LoginInterceptor()).excludePathPatterns(
                "/user/email/code",
                "/user/register",
                "/user/login/email",
                "/user/login/password",
                // 笔记详情/热门/用户笔记/点赞榜：游客可读，写操作需登录
                "/blog/*",
                "/blog/of/user",
                "/blog/likes/*",
                // 评论列表游客可读；发表/删除由 Service 校验登录态
                "/blog-comments/list",
                // 商户查询接口游客可读；POST /shop、PUT /shop 不在白名单
                "/shop/*",
                "/shop/of/type",
                "/shop/of/name",
                "/shop/nearby",
                "/shop-type/list",
                "/voucher/list/*",
                "/ai/**"
        ).order(1);
        registry.addInterceptor(new RefreshTokenInterceptor(stringRedisTemplate)).addPathPatterns("/**").order(0);
    }
}
