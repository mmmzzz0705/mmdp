package com.hmdp.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 笔记评论（带评论人信息，供前端直接渲染）
 */
@Data
public class BlogCommentDTO {
    private Long id;
    private Long userId;
    private String nickname;
    private String icon;
    private String content;
    private LocalDateTime createTime;
}
