package com.douyin.assistant.module.product.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.douyin.assistant.common.model.ApiResponse;
import com.douyin.assistant.module.product.mapper.*;
import com.douyin.assistant.module.product.model.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/competitors")
@RequiredArgsConstructor
public class CompetitorController {

    private final CompetitorMapper competitorMapper;
    private final CompetitorProductMapper competitorProductMapper;
    private final CompetitorVideoMapper competitorVideoMapper;
    private final ProductMapper productMapper;

    @GetMapping
    public ApiResponse<List<Competitor>> list() {
        return ApiResponse.ok(competitorMapper.selectList(
                new LambdaQueryWrapper<Competitor>()
                        .eq(Competitor::getIsActive, 1)
                        .orderByDesc(Competitor::getUpdatedAt)));
    }

    @PostMapping
    public ApiResponse<Competitor> add(@RequestBody Map<String, String> body) {
        String douyinId = body.get("douyinId");
        if (douyinId == null || douyinId.isBlank()) {
            return ApiResponse.error(400, "抖音号不能为空");
        }
        Competitor existing = competitorMapper.selectOne(
                new LambdaQueryWrapper<Competitor>().eq(Competitor::getDouyinId, douyinId));
        if (existing != null) {
            return ApiResponse.ok(existing);
        }
        Competitor c = new Competitor();
        c.setDouyinId(douyinId);
        c.setNickname(body.getOrDefault("nickname", ""));
        c.setNote(body.getOrDefault("note", ""));
        c.setIsActive(1);
        competitorMapper.insert(c);
        return ApiResponse.ok(c);
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> remove(@PathVariable Long id) {
        Competitor c = competitorMapper.selectById(id);
        if (c != null) {
            c.setIsActive(0);
            competitorMapper.updateById(c);
        }
        return ApiResponse.ok(null);
    }

    @GetMapping("/{id}/products")
    public ApiResponse<List<Map<String, Object>>> products(@PathVariable Long id) {
        List<CompetitorProduct> compProducts = competitorProductMapper.selectList(
                new LambdaQueryWrapper<CompetitorProduct>()
                        .eq(CompetitorProduct::getCompetitorId, id)
                        .orderByDesc(CompetitorProduct::getLastSeenAt));

        List<Map<String, Object>> result = new ArrayList<>();
        for (CompetitorProduct cp : compProducts) {
            Map<String, Object> map = new HashMap<>();
            map.put("competitorProduct", cp);
            // Check if we also have this product in our catalog
            List<Product> ours = productMapper.selectList(
                    new LambdaQueryWrapper<Product>().eq(Product::getSourceId, cp.getSourceId()));
            map.put("inOurCatalog", !ours.isEmpty());
            map.put("ourProduct", ours.isEmpty() ? null : ours.get(0));
            result.add(map);
        }
        return ApiResponse.ok(result);
    }

    @GetMapping("/{id}/videos")
    public ApiResponse<List<CompetitorVideo>> videos(@PathVariable Long id) {
        return ApiResponse.ok(competitorVideoMapper.selectList(
                new LambdaQueryWrapper<CompetitorVideo>()
                        .eq(CompetitorVideo::getCompetitorId, id)
                        .orderByDesc(CompetitorVideo::getPublishedAt)));
    }

    @GetMapping("/gap-analysis")
    public ApiResponse<Map<String, Object>> gapAnalysis() {
        List<Competitor> competitors = competitorMapper.selectList(
                new LambdaQueryWrapper<Competitor>().eq(Competitor::getIsActive, 1));

        List<Map<String, Object>> gaps = new ArrayList<>();
        for (Competitor comp : competitors) {
            List<CompetitorProduct> compProducts = competitorProductMapper.selectList(
                    new LambdaQueryWrapper<CompetitorProduct>()
                            .eq(CompetitorProduct::getCompetitorId, comp.getId()));

            List<Map<String, Object>> missed = new ArrayList<>();
            for (CompetitorProduct cp : compProducts) {
                long ourCount = productMapper.selectCount(
                        new LambdaQueryWrapper<Product>().eq(Product::getSourceId, cp.getSourceId()));
                if (ourCount == 0) {
                    Map<String, Object> gap = new HashMap<>();
                    gap.put("sourceId", cp.getSourceId());
                    gap.put("title", cp.getTitle());
                    gap.put("price", cp.getPrice());
                    gap.put("commissionRate", cp.getCommissionRate());
                    missed.add(gap);
                }
            }

            Map<String, Object> compGap = new HashMap<>();
            compGap.put("competitor", comp);
            compGap.put("totalProducts", compProducts.size());
            compGap.put("missedProducts", missed);
            gaps.add(compGap);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("competitors", gaps);
        result.put("totalCompetitors", competitors.size());
        return ApiResponse.ok(result);
    }
}
