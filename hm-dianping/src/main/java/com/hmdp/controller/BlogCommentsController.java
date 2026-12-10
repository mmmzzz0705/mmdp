package com.hmdp.controller;

import com.hmdp.dto.CommentFormDTO;
import com.hmdp.dto.Result;
import com.hmdp.service.IBlogCommentsService;
import com.hmdp.utils.UserHolder;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

/**
 * 探店笔记评论接口：游客可读，登录后可发表/删除自己的评论
 */
@RestController
@RequestMapping("/blog-comments")
public class BlogCommentsController {

    @Resource
    private IBlogCommentsService blogCommentsService;

    @GetMapping("/list")
    public Result list(@RequestParam("blogId") Long blogId) {
        return Result.ok(blogCommentsService.queryByBlogId(blogId));
    }

    @PostMapping
    public Result save(@RequestBody CommentFormDTO form) {
        return blogCommentsService.saveComment(form.getBlogId(), form.getContent(), UserHolder.getUser());
    }

    @DeleteMapping("/{id}")
    public Result delete(@PathVariable("id") Long id) {
        return blogCommentsService.deleteComment(id, UserHolder.getUser());
    }
}
