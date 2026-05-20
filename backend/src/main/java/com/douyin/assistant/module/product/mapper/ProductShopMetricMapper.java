package com.douyin.assistant.module.product.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.douyin.assistant.module.product.model.ProductShopMetric;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ProductShopMetricMapper extends BaseMapper<ProductShopMetric> {

    @Select("SELECT psm.* FROM product_shop_metric psm " +
            "INNER JOIN product p ON psm.product_id = p.id " +
            "WHERE p.category_id = #{categoryId} " +
            "AND psm.snapshot_time = (SELECT MAX(psm2.snapshot_time) FROM product_shop_metric psm2 WHERE psm2.product_id = psm.product_id)")
    List<ProductShopMetric> selectLatestByCategoryId(Long categoryId);

    @Select("SELECT * FROM product_shop_metric WHERE product_id = #{productId} ORDER BY snapshot_time DESC LIMIT 1")
    ProductShopMetric selectLatestByProductId(Long productId);
}
