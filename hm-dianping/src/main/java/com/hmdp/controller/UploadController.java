package com.hmdp.controller;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.UploadRecord;
import com.hmdp.mapper.UploadRecordMapper;
import com.hmdp.utils.AdminInterceptor;
import com.hmdp.utils.UserHolder;
import jakarta.annotation.Resource;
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
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 博客图片上传：目录由 hmdp.upload.dir 配置（Docker/Linux 与本地均可），
 * 文件名由服务端生成，后缀 + 文件头双重校验，删除时校验归属并做路径规范化，防止目录穿越与越权删除。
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

    @Resource
    private UploadRecordMapper uploadRecordMapper;

    @PostMapping("/blog")
    public Result uploadImage(@RequestParam("file") MultipartFile image) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return Result.fail("请先登录");
        }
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
        if (!matchesMagicBytes(image, suffix.toLowerCase(Locale.ROOT))) {
            return Result.fail("文件内容不是有效图片");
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
            uploadRecordMapper.insert(new UploadRecord().setUserId(user.getId()).setPath(relative));
            log.debug("文件上传成功：{}", relative);
            return Result.ok("/" + relative.replace(File.separatorChar, '/'));
        } catch (IOException e) {
            log.error("文件上传失败：{}", relative, e);
            return Result.fail("文件上传失败");
        }
    }

    /** 删除接口改为 DELETE；GET 只应用于读取，不允许带副作用；仅本人或管理员可删 */
    @DeleteMapping("/blog")
    public Result deleteBlogImg(@RequestParam("name") String filename) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return Result.fail("请先登录");
        }
        String relative = StrUtil.isBlank(filename) ? "" : StrUtil.removePrefix(filename, "/");
        if (!FILE_NAME_PATTERN.matcher(relative).matches()) {
            return Result.fail("错误的文件名称");
        }
        UploadRecord record = uploadRecordMapper.selectOne(
                new LambdaQueryWrapper<UploadRecord>().eq(UploadRecord::getPath, relative));
        boolean isAdmin = user.getRole() != null && user.getRole() >= AdminInterceptor.ROLE_ADMIN;
        if (!isAdmin && (record == null || !user.getId().equals(record.getUserId()))) {
            return Result.fail("只能删除自己上传的文件");
        }
        try {
            Path root = Path.of(uploadDir).toAbsolutePath().normalize();
            Path target = root.resolve(relative).normalize();
            if (!target.startsWith(root) || !Files.isRegularFile(target)) {
                return Result.fail("错误的文件名称");
            }
            Files.deleteIfExists(target);
            if (record != null) {
                uploadRecordMapper.deleteById(record.getId());
            }
            return Result.ok();
        } catch (IOException e) {
            log.error("文件删除失败：{}", relative, e);
            return Result.fail("文件删除失败");
        }
    }

    /** 文件头魔数校验，防止改后缀绕过 */
    private boolean matchesMagicBytes(MultipartFile image, String suffix) {
        byte[] head;
        try (InputStream in = image.getInputStream()) {
            head = in.readNBytes(12);
        } catch (IOException e) {
            return false;
        }
        if (head.length < 4) {
            return false;
        }
        return switch (suffix) {
            case "jpg", "jpeg" -> (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF;
            case "png" -> (head[0] & 0xFF) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G';
            case "gif" -> head[0] == 'G' && head[1] == 'I' && head[2] == 'F';
            case "webp" -> head.length >= 12
                    && "RIFF".equals(new String(head, 0, 4, StandardCharsets.US_ASCII))
                    && "WEBP".equals(new String(head, 8, 4, StandardCharsets.US_ASCII));
            default -> false;
        };
    }

    private String createNewFileName(String suffix) {
        String name = UUID.randomUUID().toString();
        int hash = name.hashCode();
        int d1 = hash & 0xF;
        int d2 = (hash >> 4) & 0xF;
        return StrUtil.format("blogs/{}/{}/{}.{}", d1, d2, name, suffix.toLowerCase(Locale.ROOT));
    }
}
