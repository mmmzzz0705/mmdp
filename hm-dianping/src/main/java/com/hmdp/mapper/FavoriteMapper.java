package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.entity.Blog;
import com.hmdp.entity.Favorite;
import com.hmdp.entity.Shop;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface FavoriteMapper extends BaseMapper<Favorite> {

    @Select("SELECT s.* FROM tb_favorite f JOIN tb_shop s ON f.target_id = s.id "
            + "WHERE f.user_id = #{userId} AND f.target_type = 1 "
            + "ORDER BY f.create_time DESC, f.id DESC LIMIT #{offset}, #{size}")
    List<Shop> selectFavoriteShops(@Param("userId") Long userId,
                                   @Param("offset") int offset,
                                   @Param("size") int size);

    @Select("SELECT b.* FROM tb_favorite f JOIN tb_blog b ON f.target_id = b.id "
            + "WHERE f.user_id = #{userId} AND f.target_type = 2 "
            + "ORDER BY f.create_time DESC, f.id DESC LIMIT #{offset}, #{size}")
    List<Blog> selectFavoriteBlogs(@Param("userId") Long userId,
                                   @Param("offset") int offset,
                                   @Param("size") int size);
}
