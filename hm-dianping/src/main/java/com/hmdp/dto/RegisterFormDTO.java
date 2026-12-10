package com.hmdp.dto;

import lombok.Data;

@Data
public class RegisterFormDTO {
    /**
     * 邮箱（登录账号）
     */
    private String email;
    /**
     * 邮箱验证码
     */
    private String code;
    /**
     * 密码
     */
    private String password;
    /**
     * 昵称，可为空，空则随机生成
     */
    private String nickName;
}
