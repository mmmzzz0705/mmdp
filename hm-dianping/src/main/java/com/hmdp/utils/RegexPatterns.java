package com.hmdp.utils;


public abstract class RegexPatterns {
    /**
     * 手机号正则
     * 原课程用的是 2019 年老号段（不认 192/193/195/196/197、162/165/167、174 等新号段），
     * 这里改为覆盖 13~19 全号段的通用规则。
     */
    public static final String PHONE_REGEX = "^1[3-9]\\d{9}$";
    /**
     * 邮箱正则
     */
    public static final String EMAIL_REGEX = "^[a-zA-Z0-9_-]+@[a-zA-Z0-9_-]+(\\.[a-zA-Z0-9_-]+)+$";
    /**
     * 密码正则。4~32位的字母、数字、下划线
     */
    public static final String PASSWORD_REGEX = "^\\w{4,32}$";
    /**
     * 验证码正则, 6位数字或字母
     */
    public static final String VERIFY_CODE_REGEX = "^[a-zA-Z\\d]{6}$";

}
