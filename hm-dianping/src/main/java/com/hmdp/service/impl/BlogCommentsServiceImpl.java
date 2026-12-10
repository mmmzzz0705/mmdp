package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.hmdp.dto.BlogCommentDTO;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.BlogComments;
import com.hmdp.entity.User;
import com.hmdp.mapper.BlogCommentsMapper;
import com.hmdp.service.IBlogCommentsService;
import com.hmdp.service.IBlogService;
import com.hmdp.service.IUserService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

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
        return comments.stream().map(comment -> {
            BlogCommentDTO dto = new BlogCommentDTO();
            BeanUtil.copyProperties(comment, dto);
            User user = userService.getById(comment.getUserId());
            if (user != null) {
                dto.setNickname(user.getNickName());
                dto.setIcon(user.getIcon());
            }
            return dto;
        }).collect(Collectors.toList());
    }

    @Override
    public Result saveComment(Long blogId, String content, UserDTO user) {
        if (user == null || user.getId() == null || user.getId() <= 0) {
            return Result.fail("请先登录后再评论");
        }
        if (blogId == null) {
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
        return Result.ok(comment.getId());
    }

    @Override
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
