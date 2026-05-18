package com.douyin.assistant.module.product.controller;

import com.douyin.assistant.common.model.ApiResponse;
import com.douyin.assistant.module.product.model.ProductMetric;
import com.douyin.assistant.module.product.model.ProductVideo;
import com.douyin.assistant.module.product.service.ProductService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    @GetMapping("/hot")
    public ApiResponse<Page<Map<String, Object>>> hot(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Long categoryId) {
        return ApiResponse.ok(productService.listByType("hot", page, size, categoryId));
    }

    @GetMapping("/rising")
    public ApiResponse<Page<Map<String, Object>>> rising(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Long categoryId) {
        return ApiResponse.ok(productService.listByType("rising", page, size, categoryId));
    }

    @GetMapping("/blueocean")
    public ApiResponse<Page<Map<String, Object>>> blueocean(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Long categoryId) {
        return ApiResponse.ok(productService.listByType("blueocean", page, size, categoryId));
    }

    @GetMapping("/watch")
    public ApiResponse<Page<Map<String, Object>>> watch(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Long categoryId) {
        return ApiResponse.ok(productService.listByType("watch", page, size, categoryId));
    }

    @GetMapping("/avoid")
    public ApiResponse<Page<Map<String, Object>>> avoid(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Long categoryId) {
        return ApiResponse.ok(productService.listByType("avoid", page, size, categoryId));
    }

    @GetMapping("/recommend")
    public ApiResponse<Page<Map<String, Object>>> recommend(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Long categoryId) {
        return ApiResponse.ok(productService.listByRecommend(page, size, categoryId));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        return ApiResponse.ok(productService.getDetail(id));
    }

    @GetMapping("/{id}/videos")
    public ApiResponse<List<ProductVideo>> videos(@PathVariable Long id) {
        return ApiResponse.ok(productService.getVideos(id));
    }

    @GetMapping("/{id}/metrics")
    public ApiResponse<List<ProductMetric>> metrics(@PathVariable Long id) {
        return ApiResponse.ok(productService.getMetrics(id));
    }
}
