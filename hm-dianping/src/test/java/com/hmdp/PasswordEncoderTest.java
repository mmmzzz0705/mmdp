package com.hmdp;

import com.hmdp.utils.PasswordEncoder;
import org.junit.jupiter.api.Test;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 密码升级：新密码 BCrypt；存量 MD5+salt 兼容；脏数据不再抛异常。
 */
class PasswordEncoderTest {

    @Test
    void bcryptHashAndVerify() {
        String hash = PasswordEncoder.encode("abc123");

        assertTrue(PasswordEncoder.isBCrypt(hash));
        assertNotEquals("abc123", hash, "明文不能出现在哈希中");
        assertTrue(PasswordEncoder.matches(hash, "abc123"));
        assertFalse(PasswordEncoder.matches(hash, "wrong"));
    }

    @Test
    void legacyMd5SaltStillVerifies() {
        String salt = "abcdefghijklmnopqrst";
        String legacy = salt + "@" + DigestUtils.md5DigestAsHex(
                ("abc123" + salt).getBytes(StandardCharsets.UTF_8));

        assertFalse(PasswordEncoder.isBCrypt(legacy));
        assertTrue(PasswordEncoder.matches(legacy, "abc123"));
        assertFalse(PasswordEncoder.matches(legacy, "wrong"));
    }

    @Test
    void malformedHashDoesNotThrow() {
        assertFalse(PasswordEncoder.matches("not-a-hash", "abc123"));
        assertFalse(PasswordEncoder.matches(null, "abc123"));
        assertFalse(PasswordEncoder.matches("$2a$broken", "abc123"));
    }
}
