package com.hmdp;

import com.hmdp.controller.UploadController;
import com.hmdp.dto.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 上传接口安全回归：目录穿越、非法后缀必须被拒绝且不能抛异常 */
class UploadSecurityTest {

    private UploadController controller;

    @BeforeEach
    void setUp() {
        controller = new UploadController();
        ReflectionTestUtils.setField(controller, "uploadDir", System.getProperty("java.io.tmpdir"));
    }

    @Test
    void rejectsTraversalOnDelete() {
        for (String name : new String[]{"../../etc/passwd", "/../../windows/win.ini", "blogs/a/b/..%2fsecret.png"}) {
            Result result = controller.deleteBlogImg(name);
            assertFalse(Boolean.TRUE.equals(result.getSuccess()), "应拒绝：" + name);
        }
    }

    @Test
    void rejectsNonImageSuffixOnUpload() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "evil.jsp", "text/plain", "test".getBytes(StandardCharsets.UTF_8));
        Result result = controller.uploadImage(file);
        assertFalse(Boolean.TRUE.equals(result.getSuccess()));
    }

    @Test
    void wellFormedNameReachesFileCheckWithoutException() {
        Result result = controller.deleteBlogImg(
                "/blogs/a/b/" + UUID.randomUUID() + ".png");
        assertFalse(Boolean.TRUE.equals(result.getSuccess()), "文件不存在时应正常返回失败而不是抛异常");
        assertTrue(result.getErrorMsg() != null);
    }
}
