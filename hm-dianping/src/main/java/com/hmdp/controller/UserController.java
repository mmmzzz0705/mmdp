package com.hmdp.controller;


import cn.hutool.core.bean.BeanUtil;
import com.hmdp.dto.LoginFormDTO;
import com.hmdp.dto.ProfileFormDTO;
import com.hmdp.dto.RegisterFormDTO;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.User;
import com.hmdp.entity.UserInfo;
import com.hmdp.service.IUserInfoService;
import com.hmdp.service.IUserService;
import com.hmdp.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import jakarta.annotation.Resource;

/**
 * <p>
 * 前端控制器
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/user")
public class UserController {

    @Resource
    private IUserService userService;

    @Resource
    private IUserInfoService userInfoService;

    /**
     * 发送邮箱验证码
     */
    @PostMapping("/email/code")
    public Result sendEmailCode(@RequestParam("email") String email) {
        return userService.sendEmailCode(email);
    }

    /**
     * 注册：邮箱 + 验证码 + 密码
     */
    @PostMapping("/register")
    public Result register(@RequestBody RegisterFormDTO form) {
        return userService.register(form);
    }

    /**
     * 邮箱验证码登录
     */
    @PostMapping("/login/email")
    public Result loginByCode(@RequestBody LoginFormDTO form) {
        return userService.loginByCode(form);
    }

    /**
     * 邮箱密码登录
     */
    @PostMapping("/login/password")
    public Result loginByPassword(@RequestBody LoginFormDTO form) {
        return userService.loginByPassword(form);
    }

    /**
     * 退出登录
     */
    @PostMapping("/logout")
    public Result logout(@RequestHeader(value = "authorization", required = false) String token) {
        return userService.logout(token);
    }

    /**
     * 更新个人资料
     */
    @PutMapping("/profile")
    public Result updateProfile(@RequestBody ProfileFormDTO form,
                                @RequestHeader(value = "authorization", required = false) String token) {
        return userService.updateProfile(form, token);
    }

    @GetMapping("/me")
    public Result me() {
        //  获取当前登录的用户并返回
        UserDTO user = UserHolder.getUser();
        return Result.ok(user);
    }

    @GetMapping("/info/{id}")
    public Result info(@PathVariable("id") Long userId) {
        // 查询详情
        UserInfo info = userInfoService.getById(userId);
        if (info == null) {
            // 没有详情，应该是第一次查看详情
            return Result.ok();
        }
        info.setCreateTime(null);
        info.setUpdateTime(null);
        // 公开接口不返回生日等敏感字段
        info.setBirthday(null);
        // 返回
        return Result.ok(info);
    }

    @GetMapping("/{id}")
    public Result queryById(@PathVariable("id") Long userId) {
        return publicUser(userId);
    }

    /**
     * 游客可访问的用户主页资料（白名单 /user/public/*），不暴露邮箱与手机号
     */
    @GetMapping("/public/{id}")
    public Result publicProfile(@PathVariable("id") Long userId) {
        return publicUser(userId);
    }

    private Result publicUser(Long userId) {
        User user = userService.getById(userId);
        if (user == null) {
            return Result.ok();
        }
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        // 不对外暴露邮箱、手机号与角色
        userDTO.setEmail(null);
        userDTO.setPhone(null);
        userDTO.setRole(null);
        return Result.ok(userDTO);
    }

    @PostMapping("/sign")
    public Result sign() {
        return userService.sign();
    }

    @GetMapping("/sign/count")
    public Result signCount() {
        return userService.signCount();
    }

    @GetMapping("/sign/status")
    public Result signStatus() {
        return userService.signStatus();
    }
}
