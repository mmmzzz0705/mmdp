package com.hmdp.dto;

import lombok.Data;

/**
 * 发表笔记评论的表单
 */
@Data
public class CommentFormDTO {
    private Long blogId;
    private String content;
}
