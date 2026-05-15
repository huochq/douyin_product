package com.douyin.assistant.module.product.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.douyin.assistant.module.product.mapper.CategoryMapper;
import com.douyin.assistant.module.product.model.Category;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CategoryService extends ServiceImpl<CategoryMapper, Category> {

    public List<Category> listActive() {
        return list(new LambdaQueryWrapper<Category>().eq(Category::getIsActive, 1));
    }

    public Category updateWeights(Long id, int weightSales, int weightConversion,
                                  int weightCommission, int weightCompetition, int weightQuality) {
        Category cat = getById(id);
        if (cat == null) {
            throw new IllegalArgumentException("品类不存在: " + id);
        }
        validateWeights(weightSales, weightConversion, weightCommission, weightCompetition, weightQuality);
        cat.setWeightSales(weightSales);
        cat.setWeightConversion(weightConversion);
        cat.setWeightCommission(weightCommission);
        cat.setWeightCompetition(weightCompetition);
        cat.setWeightQuality(weightQuality);
        updateById(cat);
        return cat;
    }

    private void validateWeights(int... weights) {
        for (int w : weights) {
            if (w < 0 || w > 100) {
                throw new IllegalArgumentException("权重值必须在 0-100 之间");
            }
        }
    }
}
