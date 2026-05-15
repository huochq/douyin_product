package com.douyin.assistant.module.product.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.douyin.assistant.module.product.model.Product;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ProductMapper extends BaseMapper<Product> {

    @Select("SELECT * FROM product WHERE category_id = #{categoryId}")
    List<Product> selectByCategoryId(@Param("categoryId") Long categoryId);
}
