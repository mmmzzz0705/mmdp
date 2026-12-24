package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.dto.ScrollResult;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Blog;
import com.hmdp.entity.Follow;
import com.hmdp.entity.User;
import com.hmdp.mapper.BlogMapper;
import com.hmdp.service.IBlogService;
import com.hmdp.service.IFollowService;
import com.hmdp.service.INotificationService;
import com.hmdp.service.IUserService;
import com.hmdp.utils.SystemConstants;
import com.hmdp.utils.UserHolder;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.hmdp.utils.RedisConstants.BLOG_LIKED_KEY;
import static com.hmdp.utils.RedisConstants.FEED_KEY;

/**
 * 探店笔记：列表/ Feed 装配用户信息与点赞态时改为批量查询 + Redis pipeline，
 * 避免每条笔记一次 DB + 一次 Redis 的 N+1。
 */
@Service
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements IBlogService {

    @Resource
    private IUserService userService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private IFollowService followService;

    @Resource
    private INotificationService notificationService;

    @Override
    public Result queryHotBlog(Integer current) {
        // 热度 = 点赞*2 + 评论*3，同分按发布时间倒序
        Page<Blog> page = query()
                .last("ORDER BY (IFNULL(liked, 0) * 2 + IFNULL(comments, 0) * 3) DESC, create_time DESC, id DESC")
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        List<Blog> records = page.getRecords();
        enrichBlogs(records);
        return Result.ok(records);
    }

    @Override
    public Result queryBlogById(Long id) {
        Blog blog = getById(id);
        if (blog == null) {
            return Result.fail("笔记不存在");
        }
        enrichBlogs(Collections.singletonList(blog));
        return Result.ok(blog);
    }

    @Override
    public Result likeBlog(Long id) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return Result.fail("请先登录");
        }
        Blog blog = getById(id);
        if (blog == null) {
            return Result.fail("笔记不存在");
        }
        Long userId = user.getId();
        String key = BLOG_LIKED_KEY + id;
        Double score = stringRedisTemplate.opsForZSet().score(key, userId.toString());
        if (score == null) {
            boolean isSuccess = update().setSql("liked = IFNULL(liked, 0) + 1").eq("id", id).update();
            if (isSuccess) {
                stringRedisTemplate.opsForZSet().add(key, userId.toString(), System.currentTimeMillis());
                String title = blog.getTitle() == null ? "" : blog.getTitle();
                if (title.length() > 20) {
                    title = title.substring(0, 20) + "…";
                }
                notificationService.notify(blog.getUserId(), userId, "like",
                        (user.getNickName() == null ? "有人" : user.getNickName()) + " 赞了你的笔记《" + title + "》", id);
            }
        } else {
            boolean isSuccess = update().setSql("liked = GREATEST(IFNULL(liked, 0) - 1, 0)").eq("id", id).update();
            if (isSuccess) {
                stringRedisTemplate.opsForZSet().remove(key, userId.toString());
            }
        }
        return Result.ok();
    }

    @Override
    public Result queryBlogByShop(Long shopId, Integer current) {
        if (shopId == null) {
            return Result.fail("缺少商户id");
        }
        int page = current == null || current < 1 ? 1 : current;
        Page<Blog> result = query().eq("shop_id", shopId)
                .orderByDesc("create_time", "id")
                .page(new Page<>(page, 8));
        enrichBlogs(result.getRecords());
        return Result.ok(result.getRecords());
    }

    @Override
    public Result searchBlogs(String keyword, Integer current) {
        if (StrUtil.isBlank(keyword)) {
            return Result.ok(Collections.emptyList());
        }
        String kw = keyword.trim();
        if (kw.length() > 50) {
            kw = kw.substring(0, 50);
        }
        final String safeKw = kw;
        int page = current == null || current < 1 ? 1 : current;
        Page<Blog> result = query()
                .and(w -> w.like("title", safeKw).or().like("content", safeKw))
                .orderByDesc("liked", "id")
                .page(new Page<>(page, 10));
        enrichBlogs(result.getRecords());
        return Result.ok(result.getRecords());
    }

    @Override
    public Result queryBlogLikes(Long id) {
        String key = BLOG_LIKED_KEY + id;
        Set<String> top5 = stringRedisTemplate.opsForZSet().range(key, 0, 4);
        if (top5 == null || top5.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        List<Long> ids = top5.stream().map(Long::valueOf).collect(Collectors.toList());
        String idStr = StrUtil.join(",", ids);
        List<UserDTO> userDTOS = userService.query()
                .in("id", ids)
                .last("ORDER BY FIELD(id," + idStr + ")").list()
                .stream()
                .map(user -> BeanUtil.copyProperties(user, UserDTO.class))
                .collect(Collectors.toList());
        return Result.ok(userDTOS);
    }

    @Override
    public Result saveBlog(Blog blog) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return Result.fail("请先登录");
        }
        if (StrUtil.isBlank(blog.getTitle())) {
            return Result.fail("标题不能为空");
        }
        if (StrUtil.isBlank(blog.getContent())) {
            return Result.fail("内容不能为空");
        }
        if (blog.getTitle().trim().length() > 60) {
            return Result.fail("标题不能超过 60 个字");
        }
        if (blog.getContent().length() > 2000) {
            return Result.fail("正文不能超过 2000 个字");
        }
        blog.setId(null);
        blog.setUserId(user.getId());
        blog.setTitle(blog.getTitle().trim());
        blog.setContent(sanitizeContent(blog.getContent().trim()));
        if (blog.getImages() == null) {
            blog.setImages("");
        }
        if (blog.getImages().length() > 2048) {
            return Result.fail("图片数量过多");
        }
        blog.setLiked(0);
        blog.setComments(0);
        boolean isSuccess = save(blog);
        if (!isSuccess) {
            return Result.fail("保存博文失败！");
        }
        List<Follow> follows = followService.query().eq("follow_user_id", user.getId()).list();
        if (!follows.isEmpty()) {
            // 批量 pipeline 推送，避免粉丝多时串行 ZADD 拉长接口耗时
            stringRedisTemplate.executePipelined((RedisCallback<Object>) connection -> {
                for (Follow follow : follows) {
                    byte[] key = (FEED_KEY + follow.getUserId()).getBytes(StandardCharsets.UTF_8);
                    byte[] member = blog.getId().toString().getBytes(StandardCharsets.UTF_8);
                    connection.zAdd(key, blog.getId().doubleValue(), member);
                }
                return null;
            });
        }
        return Result.ok(blog.getId());
    }

    @Override
    public Result queryBlogOfFollow(Long max, Integer offset) {
        Long userId = UserHolder.getUser().getId();
        String key = FEED_KEY + userId;
        Set<ZSetOperations.TypedTuple<String>> typedTuples = stringRedisTemplate
                .opsForZSet().reverseRangeByScoreWithScores(key, 0, max, offset, 2);
        if (typedTuples == null || typedTuples.isEmpty()) {
            return Result.ok();
        }
        ArrayList<Long> ids = new ArrayList<>(typedTuples.size());
        long minTime = 0;
        int os = 0;
        for (ZSetOperations.TypedTuple<String> tuple : typedTuples) {
            ids.add(Long.valueOf(tuple.getValue()));
            long time = tuple.getScore().longValue();
            if (time == minTime) {
                os++;
            } else {
                minTime = time;
                os = 1;
            }
        }
        String idStr = StrUtil.join(",", ids);
        List<Blog> blogs = query().in("id", ids).last("ORDER BY FIELD(id," + idStr + ")").list();
        enrichBlogs(blogs);
        ScrollResult r = new ScrollResult();
        r.setList(blogs);
        r.setMinTime(minTime);
        r.setOffset(os);
        return Result.ok(r);
    }

    /**
     * 服务端基础清洗（前端渲染时还会用 DOMPurify 做白名单过滤）：
     * 去掉脚本/内嵌框架标签、on* 事件属性与 javascript: 协议。
     */
    private String sanitizeContent(String content) {
        if (content == null) {
            return "";
        }
        String cleaned = content.replaceAll("(?is)<\\s*(script|iframe|object|embed|style|form|meta|link)[^>]*>.*?<\\s*/\\s*\\1\\s*>", "");
        cleaned = cleaned.replaceAll("(?is)<\\s*/?\\s*(script|iframe|object|embed|style|form|meta|link)[^>]*>", "");
        cleaned = cleaned.replaceAll("(?i)\\son[a-z]+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)", "");
        cleaned = cleaned.replaceAll("(?i)javascript\\s*:", "");
        return cleaned;
    }

    /** 一次性装配作者信息与点赞态，消除逐条查询 */
    @Override
    public void enrichBlogs(List<Blog> blogs) {
        if (blogs.isEmpty()) {
            return;
        }
        Set<Long> userIds = blogs.stream().map(Blog::getUserId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, User> userMap = userIds.isEmpty() ? Collections.emptyMap()
                : userService.listByIds(userIds).stream()
                    .collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
        for (Blog blog : blogs) {
            User author = userMap.get(blog.getUserId());
            if (author != null) {
                blog.setName(author.getNickName());
                blog.setIcon(author.getIcon());
            }
        }
        applyLikedInBatch(blogs);
    }

    private void applyLikedInBatch(List<Blog> blogs) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            blogs.forEach(blog -> blog.setIsLike(false));
            return;
        }
        List<Object> scores = stringRedisTemplate.executePipelined((RedisCallback<Object>) connection -> {
            byte[] member = user.getId().toString().getBytes(StandardCharsets.UTF_8);
            for (Blog blog : blogs) {
                connection.zScore((BLOG_LIKED_KEY + blog.getId()).getBytes(StandardCharsets.UTF_8), member);
            }
            return null;
        });
        for (int i = 0; i < blogs.size(); i++) {
            Object score = i < scores.size() ? scores.get(i) : null;
            blogs.get(i).setIsLike(score != null);
        }
    }
}
