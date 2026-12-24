package com.hmdp;

import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Blog;
import com.hmdp.entity.Follow;
import com.hmdp.entity.Notification;
import com.hmdp.entity.User;
import com.hmdp.entity.UserInfo;
import com.hmdp.service.IBlogCommentsService;
import com.hmdp.service.IBlogService;
import com.hmdp.service.IFavoriteService;
import com.hmdp.service.IFollowService;
import com.hmdp.service.INotificationService;
import com.hmdp.service.IUserInfoService;
import com.hmdp.service.IUserService;
import com.hmdp.utils.UserHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import jakarta.annotation.Resource;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 互动功能回归：点赞/评论/关注产生通知、关注计数、收藏切换、签到积分。
 */
@SpringBootTest
class SocialFeaturesTest {

    @Resource
    private IUserService userService;
    @Resource
    private IBlogService blogService;
    @Resource
    private IBlogCommentsService commentService;
    @Resource
    private IFollowService followService;
    @Resource
    private INotificationService notificationService;
    @Resource
    private IFavoriteService favoriteService;
    @Resource
    private IUserInfoService userInfoService;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    private User userA;
    private User userB;
    private Blog blog;

    @AfterEach
    void cleanup() {
        UserHolder.removeUser();
        if (blog != null) {
            commentService.lambdaUpdate()
                    .eq(com.hmdp.entity.BlogComments::getBlogId, blog.getId()).remove();
            notificationService.lambdaUpdate().eq(Notification::getTargetId, blog.getId()).remove();
            stringRedisTemplate.delete("blog:liked:" + blog.getId());
            blogService.removeById(blog.getId());
        }
        for (User u : new User[]{userA, userB}) {
            if (u == null) continue;
            notificationService.lambdaUpdate()
                    .eq(Notification::getUserId, u.getId()).or().eq(Notification::getFromUserId, u.getId()).remove();
            followService.lambdaUpdate()
                    .eq(Follow::getUserId, u.getId()).or().eq(Follow::getFollowUserId, u.getId()).remove();
            favoriteService.lambdaUpdate().eq(com.hmdp.entity.Favorite::getUserId, u.getId()).remove();
            userInfoService.removeById(u.getId());
            stringRedisTemplate.delete("follow:" + u.getId());
            String signKey = "sign:" + u.getId() + LocalDateTime.now().format(DateTimeFormatter.ofPattern(":yyyyMM"));
            stringRedisTemplate.delete(signKey);
            userService.removeById(u.getId());
        }
    }

    private UserDTO login(User u) {
        UserDTO d = new UserDTO();
        d.setId(u.getId());
        d.setNickName(u.getNickName());
        d.setRole(0);
        UserHolder.saveUser(d);
        return d;
    }

    @Test
    void likeCommentFollowNotifyAndCounts() {
        userA = new User().setNickName("作者A-" + UUID.randomUUID().toString().substring(0, 6)).setRole(0);
        userB = new User().setNickName("访客B-" + UUID.randomUUID().toString().substring(0, 6)).setRole(0);
        userService.save(userA);
        userService.save(userB);
        blog = new Blog().setShopId(1L).setUserId(userA.getId()).setTitle("互动测试笔记")
                .setImages("").setContent("测试").setLiked(0).setComments(0);
        blogService.save(blog);

        login(userB);
        assertTrue(Boolean.TRUE.equals(blogService.likeBlog(blog.getId()).getSuccess()));
        assertTrue(Boolean.TRUE.equals(commentService.saveComment(blog.getId(), "写得好", UserHolder.getUser()).getSuccess()));
        assertTrue(Boolean.TRUE.equals(followService.follow(userA.getId(), true).getSuccess()));

        List<Notification> notices = notificationService.lambdaQuery()
                .eq(Notification::getUserId, userA.getId()).list();
        assertEquals(3, notices.size(), "点赞/评论/关注各产生一条通知");

        UserInfo infoA = userInfoService.getById(userA.getId());
        UserInfo infoB = userInfoService.getById(userB.getId());
        assertNotNull(infoA);
        assertEquals(1, infoA.getFans());
        assertEquals(1, infoB.getFollowee());

        // 重复关注幂等，不重复计数
        followService.follow(userA.getId(), true);
        assertEquals(1, userInfoService.getById(userA.getId()).getFans());

        // 关注/粉丝列表
        List<UserDTO> fans = (List<UserDTO>) followService.queryFans(userA.getId(), 1, 10).getData();
        assertEquals(1, fans.size());
        assertEquals(userB.getNickName(), fans.get(0).getNickName());
        List<UserDTO> following = (List<UserDTO>) followService.queryFollowing(userB.getId(), 1, 10).getData();
        assertEquals(1, following.size());

        // 取消关注后计数回落
        followService.follow(userA.getId(), false);
        assertEquals(0, userInfoService.getById(userA.getId()).getFans());
    }

    @Test
    void favoriteToggleAndSignCredits() {
        userA = new User().setNickName("收藏A-" + UUID.randomUUID().toString().substring(0, 6)).setRole(0);
        userService.save(userA);
        blog = new Blog().setShopId(1L).setUserId(userA.getId()).setTitle("收藏测试")
                .setImages("").setContent("测试").setLiked(0).setComments(0);
        blogService.save(blog);

        login(userA);
        Result first = favoriteService.toggle(1, 1L);
        assertTrue(Boolean.TRUE.equals(first.getSuccess()));
        assertEquals(Boolean.TRUE, first.getData(), "首次收藏返回 true");
        assertEquals(Boolean.TRUE, favoriteService.isFavorite(1, 1L).getData());
        List<?> favShops = (List<?>) favoriteService.list(1, 1, 10).getData();
        assertEquals(1, favShops.size());

        Result second = favoriteService.toggle(1, 1L);
        assertEquals(Boolean.FALSE, second.getData(), "再次点击取消收藏");

        assertEquals(Boolean.TRUE, favoriteService.toggle(2, blog.getId()).getData());
        assertEquals(1, ((List<?>) favoriteService.list(2, 1, 10).getData()).size());

        // 签到积分
        Result sign = userService.sign();
        assertTrue(Boolean.TRUE.equals(sign.getSuccess()), String.valueOf(sign.getErrorMsg()));
        assertEquals(5, sign.getData());
        assertFalse(Boolean.TRUE.equals(userService.sign().getSuccess()), "同日重复签到应失败");
        Map<String, Object> status = (Map<String, Object>) userService.signStatus().getData();
        assertEquals(Boolean.TRUE, status.get("signedToday"));
        assertEquals(1, status.get("streak"));
        assertEquals(5, status.get("credits"));
    }
}
