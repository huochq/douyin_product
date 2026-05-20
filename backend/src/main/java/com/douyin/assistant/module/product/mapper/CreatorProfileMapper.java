package com.douyin.assistant.module.product.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.douyin.assistant.module.product.model.CreatorProfile;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CreatorProfileMapper extends BaseMapper<CreatorProfile> {

    @Select("SELECT * FROM creator_profile WHERE active = 1 LIMIT 1")
    CreatorProfile selectActive();
}
