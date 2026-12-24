package com.hmdp.service;

import com.hmdp.dto.Result;
import com.hmdp.entity.Blog;
import com.baomidou.mybatisplus.spring.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 */
public interface IBlogService extends IService<Blog> {

    Result queryHotBlog(Integer current);

    Result queryBlogById(Long id);

    Result likeBlog(Long id);

    Result queryBlogLikes(Long id);

    Result saveBlog(Blog blog);

    Result queryBlogOfFollow(Long max, Integer offset);

    /** 某商户关联的探店笔记 */
    Result queryBlogByShop(Long shopId, Integer current);

    /** 按标题/正文搜索笔记 */
    Result searchBlogs(String keyword, Integer current);

    /** 批量装配笔记作者信息与点赞态（供收藏等模块复用） */
    void enrichBlogs(java.util.List<Blog> blogs);
}
