package com.hmdp.utils;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * 密码编码器：新密码使用 BCrypt；存量「随机盐@MD5」仍可登录，
 * 登录成功后由 UserServiceImpl 透明升级为 BCrypt。
 */
public class PasswordEncoder {

    private static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder();
    private static final Pattern BCRYPT_PATTERN =
            Pattern.compile("^\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}$");

    public static String encode(String password) {
        return BCRYPT.encode(password);
    }

    public static Boolean matches(String encodedPassword, String rawPassword) {
        if (encodedPassword == null || rawPassword == null) {
            return false;
        }
        if (isBCrypt(encodedPassword)) {
            return BCRYPT.matches(rawPassword, encodedPassword);
        }
        return matchesLegacy(encodedPassword, rawPassword);
    }

    public static boolean isBCrypt(String encodedPassword) {
        return encodedPassword != null && BCRYPT_PATTERN.matcher(encodedPassword).matches();
    }

    /** 兼容课程旧数据：salt@MD5(password + salt) */
    private static boolean matchesLegacy(String encodedPassword, String rawPassword) {
        int sep = encodedPassword.indexOf('@');
        if (sep <= 0 || sep == encodedPassword.length() - 1) {
            return false;
        }
        String salt = encodedPassword.substring(0, sep);
        String legacy = salt + "@" + DigestUtils.md5DigestAsHex(
                (rawPassword + salt).getBytes(StandardCharsets.UTF_8));
        return legacy.equals(encodedPassword);
    }
}
