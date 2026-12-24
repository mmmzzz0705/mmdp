package com.hmdp.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.hmdp.dto.LoginFormDTO;
import com.hmdp.dto.ProfileFormDTO;
import com.hmdp.dto.RegisterFormDTO;
import com.hmdp.dto.Result;
import com.hmdp.entity.User;

/**
 * <p>
 *  服务类
 * </p>
 *
 */
public interface IUserService extends IService<User> {

    /**
     * 发送邮箱验证码
     */
    Result sendEmailCode(String email);

    /**
     * 邮箱 + 验证码 + 密码 注册
     */
    Result register(RegisterFormDTO form);

    /**
     * 邮箱 + 验证码 登录
     */
    Result loginByCode(LoginFormDTO form);

    /**
     * 邮箱 + 密码 登录
     */
    Result loginByPassword(LoginFormDTO form);

    /**
     * 退出登录，删除 token
     */
    Result logout(String token);

    /**
     * 更新个人资料（昵称、头像、个人介绍）
     */
    Result updateProfile(ProfileFormDTO form, String token);

    Result sign();

    Result signCount();

    /** 今日是否已签到 + 连续天数 + 当前积分 */
    Result signStatus();

}
