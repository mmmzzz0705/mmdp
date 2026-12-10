package com.hmdp.utils;

public class RedisConstants {
    public static final String LOGIN_CODE_KEY = "login:code:";
    public static final Long LOGIN_CODE_TTL = 2L;
    /**
     * 邮箱验证码 key 前缀，有效期 5 分钟
     */
    public static final String EMAIL_CODE_KEY = "login:email:code:";
    public static final Long EMAIL_CODE_TTL = 5L;
    /**
     * 发送频率限制，60 秒内不可重复发送
     */
    public static final String EMAIL_CODE_LIMIT_KEY = "login:email:limit:";
    public static final Long EMAIL_CODE_LIMIT_TTL = 60L;
    public static final String LOGIN_USER_KEY = "login:token:";
    public static final Long LOGIN_USER_TTL = 300L;

    public static final Long CACHE_NULL_TTL = 2L;

    public static final Long CACHE_SHOP_TTL = 30L;
    public static final String CACHE_SHOP_KEY = "cache:shop:";

    public static final String LOCK_SHOP_KEY = "lock:shop:";
    public static final Long LOCK_SHOP_TTL = 10L;

    public static final String SECKILL_STOCK_KEY = "seckill:stock:";
    public static final String BLOG_LIKED_KEY = "blog:liked:";
    public static final String FEED_KEY = "feed:";
    public static final String SHOP_GEO_KEY = "shop:geo:";
    /** 不限分类的商户坐标集合，用于地图按地点/半径检索 */
    public static final String SHOP_GEO_ALL_KEY = "shop:geo:all";
    public static final String USER_SIGN_KEY = "sign:";
}
