package com.douyin.assistant.module.product.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.douyin.assistant.module.product.model.ProductMetric;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface ProductMetricMapper extends BaseMapper<ProductMetric> {

    @Select("SELECT pm.* FROM product_metric pm " +
            "INNER JOIN (SELECT product_id, MAX(snapshot_time) AS max_time " +
            "FROM product_metric GROUP BY product_id) latest " +
            "ON pm.product_id = latest.product_id AND pm.snapshot_time = latest.max_time")
    List<ProductMetric> selectLatestMetrics();

    @Select("SELECT pm.* FROM product_metric pm " +
            "INNER JOIN (SELECT product_id, MAX(snapshot_time) AS max_time " +
            "FROM product_metric GROUP BY product_id) latest " +
            "ON pm.product_id = latest.product_id AND pm.snapshot_time = latest.max_time " +
            "INNER JOIN product p ON pm.product_id = p.id " +
            "WHERE p.category_id = #{categoryId}")
    List<ProductMetric> selectLatestByCategoryId(@Param("categoryId") Long categoryId);

    @Select("SELECT pm.* FROM product_metric pm " +
            "INNER JOIN product p ON pm.product_id = p.id " +
            "WHERE p.category_id = #{categoryId} " +
            "AND pm.snapshot_time >= #{since} " +
            "ORDER BY pm.product_id, pm.snapshot_time ASC")
    List<ProductMetric> selectMetricsByCategoryIdSince(
            @Param("categoryId") Long categoryId,
            @Param("since") LocalDateTime since);
}
