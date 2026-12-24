package com.hmdp.config;

import com.hmdp.utils.AdminInterceptor;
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
                "/shop/rank",
                "/shop/search",
                "/shop-type/list",
                "/voucher/list/*",
                // 公开的用户主页信息（游客可看他人主页，不含邮箱/手机号）
                "/user/public/*",
                "/user/info/*",
                // 笔记搜索 / 商户关联笔记
                "/blog/search",
                "/blog/of/shop",
                // 评价列表与统计游客可读，发表评价需登录
                "/review/list",
                "/review/stats/*",
                // 关注/粉丝列表游客可读
                "/follow/following/*",
                "/follow/fans/*",
                // 接口文档与健康检查
                "/v3/api-docs/**",
                "/swagger-ui/**",
                "/swagger-ui.html",
                "/actuator/health",
                "/ai/**"
        ).order(1);
        // 管理接口（改商户、建券）需要商家/管理员角色
        registry.addInterceptor(new AdminInterceptor())
                .addPathPatterns("/shop", "/voucher", "/voucher/seckill")
                .order(2);
        registry.addInterceptor(new RefreshTokenInterceptor(stringRedisTemplate)).addPathPatterns("/**").order(0);
    }
}
