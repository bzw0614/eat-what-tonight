package com.dinnerplan.recipe.controller;

import com.dinnerplan.auth.UserContext;
import com.dinnerplan.common.api.ApiResponse;
import com.dinnerplan.common.api.PageResult;
import com.dinnerplan.recipe.dto.RecipeStatusRequest;
import com.dinnerplan.recipe.dto.SaveRecipeRequest;
import com.dinnerplan.recipe.service.RecipeService;
import com.dinnerplan.recipe.vo.RecipeCardVO;
import com.dinnerplan.recipe.vo.RecipeDetailVO;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;



@RestController
@RequestMapping("/v1/recipes")
@RequiredArgsConstructor
public class RecipeController {

    private final RecipeService recipeService;

    @GetMapping
    public ApiResponse<PageResult<RecipeCardVO>> list(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(recipeService.list(UserContext.requireUserId(),
                category, keyword, page, size));
    }

    @GetMapping("/recommend")
    public ApiResponse<List<RecipeCardVO>> recommend(
            @RequestParam(required = false) Integer count,
            @RequestParam(required = false) Integer recentDays) {
        return ApiResponse.ok(recipeService.recommend(UserContext.requireUserId(), count, recentDays));
    }

    @GetMapping("/{id}")
    public ApiResponse<RecipeDetailVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(recipeService.detail(UserContext.requireUserId(), id));
    }

    @PostMapping
    public ApiResponse<RecipeDetailVO> create(@Valid @RequestBody SaveRecipeRequest request) {
        return ApiResponse.ok(recipeService.create(UserContext.requireUserId(), request));
    }

    @PutMapping("/{id}")
    public ApiResponse<RecipeDetailVO> update(@PathVariable Long id,
                                              @Valid @RequestBody SaveRecipeRequest request) {
        return ApiResponse.ok(recipeService.update(UserContext.requireUserId(), id, request));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<RecipeDetailVO> updateStatus(@PathVariable Long id,
                                                    @Valid @RequestBody RecipeStatusRequest request) {
        return ApiResponse.ok(recipeService.updateStatus(
                UserContext.requireUserId(), id, request.getStatus()));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        recipeService.delete(UserContext.requireUserId(), id);
        return ApiResponse.ok();
    }
}
