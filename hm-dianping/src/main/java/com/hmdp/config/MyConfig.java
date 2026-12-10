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
        // Spring 6+ 使用 PathPatternParser，排除路径必须带前导斜杠
        registry.addInterceptor(new LoginInterceptor()).excludePathPatterns(
                "/user/email/code",
                "/user/register",
                "/user/login/email",
                "/user/login/password",
                // 笔记详情与点赞列表游客可见
                "/blog/*",
                "/blog/likes/*",
                // 评论列表游客可见；写操作在 Controller 内校验登录态
                "/blog-comments/**",
                "/shop/**",
                "/shop-type/**",
                "/upload/**",
                "/voucher/**",
                "/ai/**"
        ).order(1);
        registry.addInterceptor(new RefreshTokenInterceptor(stringRedisTemplate)).addPathPatterns("/**").order(0);
    }
}
