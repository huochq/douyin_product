package com.douyin.assistant.module.product.controller;

import com.douyin.assistant.common.model.ApiResponse;
import com.douyin.assistant.module.product.model.Category;
import com.douyin.assistant.module.product.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    @GetMapping
    public ApiResponse<List<Category>> list() {
        return ApiResponse.ok(categoryService.listActive());
    }

    @PutMapping("/{id}/weights")
    public ApiResponse<Category> updateWeights(@PathVariable Long id,
                                                @RequestBody Map<String, Integer> body) {
        Category updated = categoryService.updateWeights(id,
                body.getOrDefault("weight_sales", 25),
                body.getOrDefault("weight_conversion", 25),
                body.getOrDefault("weight_commission", 25),
                body.getOrDefault("weight_competition", 25),
                body.getOrDefault("weight_quality", 15));
        return ApiResponse.ok(updated);
    }
}
