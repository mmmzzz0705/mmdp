package com.hmdp.dto;

import lombok.Data;

@Data
public class LoginFormDTO {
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
}
