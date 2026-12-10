package com.hmdp.controller;

import cn.hutool.core.util.StrUtil;
import com.hmdp.dto.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 博客图片上传：目录由 hmdp.upload.dir 配置（Docker/Linux 与本地均可），
 * 文件名由服务端生成，删除时做白名单 + 规范化路径双重校验，防止目录穿越。
 */
@Slf4j
@RestController
@RequestMapping("/upload")
public class UploadController {

    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_SUFFIX = Set.of("jpg", "jpeg", "png", "gif", "webp");
    private static final Pattern FILE_NAME_PATTERN =
            Pattern.compile("^blogs/[0-9a-f]/[0-9a-f]/[0-9a-f-]{36}\\.[a-zA-Z0-9]+$");

    /** 上传根目录，可用 UPLOAD_DIR 环境变量覆盖；nginx 需把该目录映射到 /imgs */
    @Value("${hmdp.upload.dir:upload}")
    private String uploadDir;

    @PostMapping("/blog")
    public Result uploadImage(@RequestParam("file") MultipartFile image) {
        if (image == null || image.isEmpty()) {
            return Result.fail("文件不能为空");
        }
        if (image.getSize() > MAX_FILE_SIZE) {
            return Result.fail("图片不能超过 10MB");
        }
        String suffix = StrUtil.subAfter(image.getOriginalFilename(), ".", true);
        if (StrUtil.isBlank(suffix) || !ALLOWED_SUFFIX.contains(suffix.toLowerCase(Locale.ROOT))) {
            return Result.fail("仅支持 jpg/jpeg/png/gif/webp 图片");
        }
        // 落盘用相对路径，避免 new File(parent, "/blogs/...") 在 Linux 下忽略 parent
        String relative = createNewFileName(suffix);
        try {
            Path root = Path.of(uploadDir).toAbsolutePath().normalize();
            Path target = root.resolve(relative).normalize();
            if (!target.startsWith(root)) {
                return Result.fail("非法文件路径");
            }
            Files.createDirectories(target.getParent());
            image.transferTo(target.toFile());
            log.debug("文件上传成功：{}", relative);
            return Result.ok("/" + relative.replace(File.separatorChar, '/'));
        } catch (IOException e) {
            log.error("文件上传失败：{}", relative, e);
            return Result.fail("文件上传失败");
        }
    }

    /** 删除接口改为 DELETE；GET 只应用于读取，不允许带副作用 */
    @DeleteMapping("/blog")
    public Result deleteBlogImg(@RequestParam("name") String filename) {
        String relative = StrUtil.isBlank(filename) ? "" : StrUtil.removePrefix(filename, "/");
        if (!FILE_NAME_PATTERN.matcher(relative).matches()) {
            return Result.fail("错误的文件名称");
        }
        try {
            Path root = Path.of(uploadDir).toAbsolutePath().normalize();
            Path target = root.resolve(relative).normalize();
            if (!target.startsWith(root) || !Files.isRegularFile(target)) {
                return Result.fail("错误的文件名称");
            }
            Files.deleteIfExists(target);
            return Result.ok();
        } catch (IOException e) {
            log.error("文件删除失败：{}", relative, e);
            return Result.fail("文件删除失败");
        }
    }

    private String createNewFileName(String suffix) {
        String name = UUID.randomUUID().toString();
        int hash = name.hashCode();
        int d1 = hash & 0xF;
        int d2 = (hash >> 4) & 0xF;
        return StrUtil.format("blogs/{}/{}/{}.{}", d1, d2, name, suffix.toLowerCase(Locale.ROOT));
    }
}
