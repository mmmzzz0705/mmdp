package com.hmdp.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.hmdp.dto.BlogCommentDTO;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.BlogComments;

import java.util.List;

public interface IBlogCommentsService extends IService<BlogComments> {

    /** 查询某篇笔记的评论（只返回正常状态的评论，附带评论人昵称/头像） */
    List<BlogCommentDTO> queryByBlogId(Long blogId);

    /** 发表评论，返回评论 id */
    Result saveComment(Long blogId, String content, UserDTO user);

    /** 删除自己的评论，并回退笔记评论数 */
    Result deleteComment(Long id, UserDTO user);
}
