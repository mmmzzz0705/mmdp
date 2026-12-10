package com.hmdp;

import com.hmdp.dto.BlogCommentDTO;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Blog;
import com.hmdp.entity.User;
import com.hmdp.service.IBlogCommentsService;
import com.hmdp.service.IBlogService;
import com.hmdp.service.IUserService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import jakarta.annotation.Resource;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 笔记评论模块：发表 -> 查询（带昵称）-> 删除 -> 计数回退。
 */
@SpringBootTest
class BlogCommentsServiceTest {

    @Resource
    private IBlogCommentsService commentService;

    @Resource
    private IBlogService blogService;

    @Resource
    private IUserService userService;

    @Test
    void saveQueryAndDeleteComment() {
        User user = new User().setNickName("评论测试-" + UUID.randomUUID().toString().substring(0, 6));
        userService.save(user);
        Blog blog = new Blog()
                .setShopId(1L)
                .setUserId(user.getId())
                .setTitle("评论测试笔记")
                .setImages("")
                .setContent("测试内容")
                .setLiked(0)
                .setComments(0);
        blogService.save(blog);

        try {
            UserDTO current = new UserDTO();
            current.setId(user.getId());
            current.setNickName(user.getNickName());

            Result saved = commentService.saveComment(blog.getId(), "  这家店不错  ", current);
            assertTrue(Boolean.TRUE.equals(saved.getSuccess()));

            List<BlogCommentDTO> comments = commentService.queryByBlogId(blog.getId());
            assertEquals(1, comments.size());
            assertEquals("这家店不错", comments.get(0).getContent(), "应去掉首尾空格");
            assertEquals(user.getNickName(), comments.get(0).getNickname(), "应带上评论人昵称");
            assertEquals(1, blogService.getById(blog.getId()).getComments(), "评论数应 +1");

            Result deleted = commentService.deleteComment((Long) saved.getData(), current);
            assertTrue(Boolean.TRUE.equals(deleted.getSuccess()));
            assertTrue(commentService.queryByBlogId(blog.getId()).isEmpty());
            assertEquals(0, blogService.getById(blog.getId()).getComments(), "评论数应回退");

            UserDTO stranger = new UserDTO();
            stranger.setId(0L);
            Result forbidden = commentService.saveComment(blog.getId(), "hello", stranger);
            assertFalse(Boolean.TRUE.equals(forbidden.getSuccess()));
        } finally {
            commentService.lambdaUpdate().eq(com.hmdp.entity.BlogComments::getBlogId, blog.getId()).remove();
            blogService.removeById(blog.getId());
            userService.removeById(user.getId());
        }
    }
}
