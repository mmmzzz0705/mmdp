package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Follow;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * <p>
 *  Mapper 接口
 * </p>
 */
public interface FollowMapper extends BaseMapper<Follow> {

    /**
     * 共同关注以数据库为准，避免 Redis Set 与库表双数据源不一致或历史数据未回填。
     */
    @Select("SELECT u.id, u.nick_name AS nickName, u.icon "
            + "FROM tb_follow f JOIN tb_user u ON f.user_id = u.id "
            + "WHERE f.follow_user_id = #{otherId} "
            + "AND f.user_id IN (SELECT follow_user_id FROM tb_follow WHERE user_id = #{userId})")
    List<UserDTO> selectCommonFollowers(@Param("userId") Long userId, @Param("otherId") Long otherId);

    /** 某用户关注的人 */
    @Select("SELECT u.id, u.nick_name AS nickName, u.icon "
            + "FROM tb_follow f JOIN tb_user u ON f.follow_user_id = u.id "
            + "WHERE f.user_id = #{userId} ORDER BY f.create_time DESC, f.id DESC "
            + "LIMIT #{offset}, #{size}")
    List<UserDTO> selectFollowing(@Param("userId") Long userId,
                                  @Param("offset") int offset,
                                  @Param("size") int size);

    /** 某用户的粉丝 */
    @Select("SELECT u.id, u.nick_name AS nickName, u.icon "
            + "FROM tb_follow f JOIN tb_user u ON f.user_id = u.id "
            + "WHERE f.follow_user_id = #{userId} ORDER BY f.create_time DESC, f.id DESC "
            + "LIMIT #{offset}, #{size}")
    List<UserDTO> selectFans(@Param("userId") Long userId,
                             @Param("offset") int offset,
                             @Param("size") int size);
}
