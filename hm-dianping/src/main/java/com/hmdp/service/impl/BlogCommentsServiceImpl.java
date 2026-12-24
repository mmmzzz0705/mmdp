package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.hmdp.dto.BlogCommentDTO;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Blog;
import com.hmdp.entity.BlogComments;
import com.hmdp.entity.User;
import com.hmdp.mapper.BlogCommentsMapper;
import com.hmdp.service.IBlogCommentsService;
import com.hmdp.service.IBlogService;
import com.hmdp.service.INotificationService;
import com.hmdp.service.IUserService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 探店笔记评论服务
 */
@Service
public class BlogCommentsServiceImpl extends ServiceImpl<BlogCommentsMapper, BlogComments>
        implements IBlogCommentsService {

    @Resource
    private IUserService userService;

    @Resource
    private IBlogService blogService;

    @Resource
    private INotificationService notificationService;

    @Override
    public List<BlogCommentDTO> queryByBlogId(Long blogId) {
        if (blogId == null) {
            return Collections.emptyList();
        }
        List<BlogComments> comments = lambdaQuery()
                .eq(BlogComments::getBlogId, blogId)
                // status 为 null 的老数据也视为正常
                .and(w -> w.isNull(BlogComments::getStatus).or().eq(BlogComments::getStatus, false))
                .orderByDesc(BlogComments::getCreateTime)
                .list();
        if (comments.isEmpty()) {
            return Collections.emptyList();
        }
        // 批量查评论人，避免逐条 getById 的 N+1
        java.util.Set<Long> userIds = comments.stream()
                .map(BlogComments::getUserId).filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        java.util.Map<Long, User> userMap = userIds.isEmpty() ? Collections.emptyMap()
                : userService.listByIds(userIds).stream()
                    .collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
        return comments.stream().map(comment -> {
            BlogCommentDTO dto = new BlogCommentDTO();
            BeanUtil.copyProperties(comment, dto);
            User user = userMap.get(comment.getUserId());
            if (user != null) {
                dto.setNickname(user.getNickName());
                dto.setIcon(user.getIcon());
            }
            return dto;
        }).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public Result saveComment(Long blogId, String content, UserDTO user) {
        if (user == null || user.getId() == null || user.getId() <= 0) {
            return Result.fail("请先登录后再评论");
        }
        if (blogId == null) {
            return Result.fail("笔记不存在");
        }
        Blog blog = blogService.getById(blogId);
        if (blog == null) {
            return Result.fail("笔记不存在");
        }
        String text = StrUtil.isBlank(content) ? null : content.trim();
        if (text == null) {
            return Result.fail("评论内容不能为空");
        }
        if (text.length() > 255) {
            return Result.fail("评论最多 255 个字");
        }
        BlogComments comment = new BlogComments()
                .setUserId(user.getId())
                .setBlogId(blogId)
                .setParentId(0L)
                .setAnswerId(0L)
                .setContent(text)
                .setLiked(0)
                .setStatus(false);
        save(comment);
        blogService.update()
                .setSql("comments = IFNULL(comments, 0) + 1")
                .eq("id", blogId)
                .update();
        String brief = text.length() > 30 ? text.substring(0, 30) + "…" : text;
        notificationService.notify(blog.getUserId(), user.getId(), "comment",
                (user.getNickName() == null ? "有人" : user.getNickName()) + " 评论了你的笔记：" + brief, blogId);
        return Result.ok(comment.getId());
    }

    @Override
    @Transactional
    public Result deleteComment(Long id, UserDTO user) {
        if (user == null || user.getId() == null || user.getId() <= 0) {
            return Result.fail("请先登录");
        }
        BlogComments comment = getById(id);
        if (comment == null) {
            return Result.fail("评论不存在");
        }
        if (!user.getId().equals(comment.getUserId())) {
            return Result.fail("只能删除自己的评论");
        }
        removeById(id);
        blogService.update()
                .setSql("comments = GREATEST(IFNULL(comments, 0) - 1, 0)")
                .eq("id", comment.getBlogId())
                .update();
        return Result.ok();
    }
}
