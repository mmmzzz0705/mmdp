package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.hmdp.dto.LoginFormDTO;
import com.hmdp.dto.ProfileFormDTO;
import com.hmdp.dto.RegisterFormDTO;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.User;
import com.hmdp.entity.UserInfo;
import com.hmdp.mapper.UserMapper;
import com.hmdp.service.IUserInfoService;
import com.hmdp.service.IUserService;
import com.hmdp.service.MailService;
import com.hmdp.utils.AdminInterceptor;
import com.hmdp.utils.PasswordEncoder;
import com.hmdp.utils.RegexPatterns;
import com.hmdp.utils.RegexUtils;
import com.hmdp.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import jakarta.annotation.Resource;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.*;
import static com.hmdp.utils.SystemConstants.USER_NICK_NAME_PREFIX;

/**
 * <p>
 * 服务实现类
 * </p>
 */
@Slf4j
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private MailService mailService;

    @Resource
    private IUserInfoService userInfoService;

    /**
     * 开发模式：验证码回显给前端，方便本地演示
     */
    @Value("${hmdp.mail.dev-echo:false}")
    private boolean devEcho;

    /** 管理员邮箱白名单，逗号分隔；匹配的账号登录/注册后自动提升为管理员 */
    @Value("${hmdp.admin-emails:}")
    private String adminEmails;

    @Override
    public Result sendEmailCode(String email) {
        // 1.校验邮箱
        if (RegexUtils.isEmailInvalid(email)) {
            return Result.fail("邮箱格式错误");
        }
        // 2.频率限制：60 秒内只能发一次
        Boolean first = stringRedisTemplate.opsForValue()
                .setIfAbsent(EMAIL_CODE_LIMIT_KEY + email, "1", EMAIL_CODE_LIMIT_TTL, TimeUnit.SECONDS);
        if (Boolean.FALSE.equals(first)) {
            return Result.fail("发送太频繁，请稍后再试");
        }
        // 3.生成验证码
        String code = RandomUtil.randomNumbers(6);
        // 4.写入 redis，5 分钟有效
        stringRedisTemplate.opsForValue()
                .set(EMAIL_CODE_KEY + email, code, EMAIL_CODE_TTL, TimeUnit.MINUTES);
        // 5.发送（真实发信成功时不打日志，避免验证码泄漏）
        boolean sent = mailService.sendCode(email, code, EMAIL_CODE_TTL.intValue());
        // 6.仅显式开启开发回显时才返回验证码；SMTP 故障绝不回显，避免任意邮箱借此注册/登录
        Map<String, Object> data = new HashMap<>(4);
        data.put("expireMinutes", EMAIL_CODE_TTL);
        if (devEcho) {
            data.put("devCode", code);
        }
        return Result.ok(data);
    }

    @Override
    public Result register(RegisterFormDTO form) {
        String email = trim(form.getEmail());
        String password = form.getPassword();
        // 1.参数校验
        if (RegexUtils.isEmailInvalid(email)) {
            return Result.fail("邮箱格式错误");
        }
        if (password == null || !password.matches(RegexPatterns.PASSWORD_REGEX)) {
            return Result.fail("密码需为 4~32 位字母、数字或下划线");
        }
        if (StrUtil.isNotBlank(form.getNickName()) && form.getNickName().trim().length() > 32) {
            return Result.fail("昵称不能超过 32 个字符");
        }
        // 2.校验验证码
        Result codeCheck = checkCode(email, form.getCode());
        if (!Boolean.TRUE.equals(codeCheck.getSuccess())) {
            return codeCheck;
        }
        // 3.邮箱是否已注册
        if (query().eq("email", email).count() > 0) {
            return Result.fail("该邮箱已注册，请直接登录");
        }
        // 4.创建用户
        User user = new User()
                .setEmail(email)
                .setPassword(PasswordEncoder.encode(password))
                .setIcon("");
        String nickName = StrUtil.isBlank(form.getNickName())
                ? USER_NICK_NAME_PREFIX + RandomUtil.randomString(8)
                : form.getNickName().trim();
        user.setNickName(nickName);
        save(user);
        // 5.注册成功直接签发 token
        return Result.ok(createToken(user));
    }

    @Override
    public Result loginByCode(LoginFormDTO form) {
        String email = trim(form.getEmail());
        if (RegexUtils.isEmailInvalid(email)) {
            return Result.fail("邮箱格式错误");
        }
        Result codeCheck = checkCode(email, form.getCode());
        if (!Boolean.TRUE.equals(codeCheck.getSuccess())) {
            return codeCheck;
        }
        User user = query().eq("email", email).one();
        if (user == null) {
            return Result.fail("该邮箱尚未注册，请先注册");
        }
        return Result.ok(createToken(user));
    }

    @Override
    public Result loginByPassword(LoginFormDTO form) {
        String email = trim(form.getEmail());
        String password = form.getPassword();
        if (RegexUtils.isEmailInvalid(email)) {
            return Result.fail("邮箱格式错误");
        }
        if (StrUtil.isBlank(password)) {
            return Result.fail("密码不能为空");
        }
        User user = query().eq("email", email).one();
        if (user == null || StrUtil.isBlank(user.getPassword())
                || !PasswordEncoder.matches(user.getPassword(), password)) {
            return Result.fail("邮箱或密码错误");
        }
        // 存量 MD5+salt 用户：验证通过后透明升级为 BCrypt，下次登录即走新算法
        if (!PasswordEncoder.isBCrypt(user.getPassword())) {
            User upgrade = new User();
            upgrade.setId(user.getId());
            upgrade.setPassword(PasswordEncoder.encode(password));
            updateById(upgrade);
        }
        return Result.ok(createToken(user));
    }

    @Override
    public Result logout(String token) {
        if (StrUtil.isNotBlank(token)) {
            stringRedisTemplate.delete(LOGIN_USER_KEY + token);
        }
        return Result.ok();
    }

    @Override
    @Transactional
    public Result updateProfile(ProfileFormDTO form, String token) {
        UserDTO current = UserHolder.getUser();
        if (current == null) {
            return Result.fail("请先登录");
        }
        Long userId = current.getId();

        // 1.先完成所有校验，避免昵称已写入库、介绍超长才报错导致半更新
        String nickName = null;
        if (StrUtil.isNotBlank(form.getNickName())) {
            nickName = form.getNickName().trim();
            if (nickName.length() > 32) {
                return Result.fail("昵称不能超过 32 个字符");
            }
        }
        String introduce = null;
        if (form.getIntroduce() != null) {
            introduce = form.getIntroduce().trim();
            if (introduce.length() > 128) {
                return Result.fail("个人介绍不能超过 128 个字符");
            }
        }

        User user = getById(userId);
        if (user == null) {
            return Result.fail("用户不存在");
        }
        if (nickName != null) {
            user.setNickName(nickName);
        }
        if (form.getIcon() != null) {
            user.setIcon(form.getIcon());
        }
        updateById(user);

        if (introduce != null) {
            UserInfo info = userInfoService.getById(userId);
            if (info == null) {
                userInfoService.save(new UserInfo().setUserId(userId).setIntroduce(introduce));
            } else {
                info.setIntroduce(introduce);
                userInfoService.updateById(info);
            }
        }

        // 2.会话缓存同步放到事务提交后，防止 DB 回滚但 Redis 已是新值
        final String finalNickName = user.getNickName();
        final String finalIcon = user.getIcon() == null ? "" : user.getIcon();
        final String finalToken = token;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                if (StrUtil.isBlank(finalToken)) {
                    return;
                }
                String key = LOGIN_USER_KEY + finalToken;
                stringRedisTemplate.opsForHash().put(key, "nickName", finalNickName);
                stringRedisTemplate.opsForHash().put(key, "icon", finalIcon);
                stringRedisTemplate.expire(key, LOGIN_USER_TTL, TimeUnit.MINUTES);
            }
        });
        return Result.ok();
    }

    /**
     * 校验验证码，校验通过后立即删除，防止重复使用
     */
    private Result checkCode(String email, String code) {
        if (RegexUtils.isCodeInvalid(code)) {
            return Result.fail("验证码格式错误");
        }
        String cacheCode = stringRedisTemplate.opsForValue().get(EMAIL_CODE_KEY + email);
        if (!Objects.equals(cacheCode, code)) {
            return Result.fail("验证码错误或已过期");
        }
        stringRedisTemplate.delete(EMAIL_CODE_KEY + email);
        return Result.ok();
    }

    /**
     * 生成 token 并把用户信息写入 redis
     */
    private String createToken(User user) {
        promoteAdminIfNeeded(user);
        String token = UUID.randomUUID().toString().replace("-", "");
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        Map<String, Object> userMap = BeanUtil.beanToMap(userDTO, new HashMap<>(), CopyOptions.create()
                .setIgnoreNullValue(true)
                // 邮箱注册的用户没有手机号，这里要兼容 null，否则 toString 会 NPE
                .setFieldValueEditor((fieldName, fieldValue) -> fieldValue == null ? "" : fieldValue.toString()));
        String key = LOGIN_USER_KEY + token;
        stringRedisTemplate.opsForHash().putAll(key, userMap);
        stringRedisTemplate.expire(key, LOGIN_USER_TTL, TimeUnit.MINUTES);
        return token;
    }

    /** 邮箱在 hmdp.admin-emails 白名单内则提升为管理员（role=2） */
    private void promoteAdminIfNeeded(User user) {
        if (user == null || user.getId() == null) {
            return;
        }
        if (user.getRole() != null && user.getRole() >= AdminInterceptor.ROLE_ADMIN) {
            return;
        }
        if (StrUtil.isBlank(adminEmails) || StrUtil.isBlank(user.getEmail())) {
            return;
        }
        boolean matched = false;
        for (String item : adminEmails.split(",")) {
            if (item.trim().equalsIgnoreCase(user.getEmail())) {
                matched = true;
                break;
            }
        }
        if (!matched) {
            return;
        }
        User patch = new User();
        patch.setId(user.getId());
        patch.setRole(AdminInterceptor.ROLE_ADMIN);
        updateById(patch);
        user.setRole(AdminInterceptor.ROLE_ADMIN);
    }

    private String trim(String s) {
        return s == null ? null : s.trim().toLowerCase();
    }

    @Override
    public Result sign() {
        UserDTO current = UserHolder.getUser();
        if (current == null) {
            return Result.fail("请先登录");
        }
        //1.获取当前用户
        Long userId = current.getId();
        //2.获取当前日期
        LocalDateTime now = LocalDateTime.now();
        //3.拼接key
        String keySuffix = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));
        String key = USER_SIGN_KEY + userId + keySuffix;
        //4.获取当前是这个月第几天
        int dayOfMonth = now.getDayOfMonth();
        //5.重复签到拦截 + 写入位图
        Boolean already = stringRedisTemplate.opsForValue().getBit(key, dayOfMonth - 1);
        if (Boolean.TRUE.equals(already)) {
            return Result.fail("今日已签到");
        }
        stringRedisTemplate.opsForValue().setBit(key, dayOfMonth - 1, true);
        // 90 天后过期，避免 sign:{userId}:yyyyMM 键无限堆积
        stringRedisTemplate.expire(key, 90, TimeUnit.DAYS);
        // 签到奖励积分 +5（每天仅一次）
        return Result.ok(addSignCredits(userId, 5));
    }

    @Override
    public Result signStatus() {
        UserDTO current = UserHolder.getUser();
        if (current == null) {
            return Result.fail("请先登录");
        }
        Long userId = current.getId();
        LocalDateTime now = LocalDateTime.now();
        String key = USER_SIGN_KEY + userId + now.format(DateTimeFormatter.ofPattern(":yyyyMM"));
        boolean signedToday = Boolean.TRUE.equals(
                stringRedisTemplate.opsForValue().getBit(key, now.getDayOfMonth() - 1));
        Object streakObj = signCount().getData();
        int streak = streakObj instanceof Number n ? n.intValue() : 0;
        UserInfo info = userInfoService.getById(userId);
        int credits = info == null || info.getCredits() == null ? 0 : info.getCredits();
        Map<String, Object> data = new HashMap<>(4);
        data.put("signedToday", signedToday);
        data.put("streak", streak);
        data.put("credits", credits);
        return Result.ok(data);
    }

    private int addSignCredits(Long userId, int delta) {
        UserInfo info = userInfoService.getById(userId);
        if (info == null) {
            userInfoService.save(new UserInfo().setUserId(userId).setCredits(delta));
            return delta;
        }
        int before = info.getCredits() == null ? 0 : info.getCredits();
        userInfoService.lambdaUpdate()
                .setSql("credits = IFNULL(credits, 0) + " + delta)
                .eq(UserInfo::getUserId, userId)
                .update();
        return before + delta;
    }

    @Override
    public Result signCount() {
        //1.获取当前用户
        Long userId = UserHolder.getUser().getId();
        //2.获取当前日期
        LocalDateTime now = LocalDateTime.now();
        //3.拼接key
        String keySuffix = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));
        String key = USER_SIGN_KEY + userId + keySuffix;
        //4.获取当前是这个月第几天
        int dayOfMonth = now.getDayOfMonth();
        //5.获取本月截止今天为止所有的签到记录，返回十进制数字
        List<Long> result = stringRedisTemplate.opsForValue().bitField(
                key, BitFieldSubCommands.create()
                        .get(BitFieldSubCommands.BitFieldType.unsigned(dayOfMonth)).valueAt(0)
        );
        if (result == null || result.isEmpty()) {
            //没有任何签到结果
            return Result.ok(0);
        }
        Long num = result.get(0);
        if (num == null || num == 0) {
            return Result.ok(0);
        }
        //6.循环遍历
        int count = 0;
        while (true) {
            //6.1让这个数字与1做与运算，得到数字最后一个bit位，判断这个bit位是否为0
            if ((num & 1) == 0) {
                //为0，则未签到，结束
                break;
            } else {
                //如果不为0，已经签到，count+1
                count++;
            }
            //把num右移一位，抛弃最后一个bit位，继续下一个bit位
            num >>>= 1;
        }
        return Result.ok(count);
    }
}
