package com.dinnerplan.recipe.controller;

import com.dinnerplan.auth.UserContext;
import com.dinnerplan.common.api.ApiResponse;
import com.dinnerplan.recipe.dto.CreateRecipeCategoryRequest;
import com.dinnerplan.recipe.service.RecipeCategoryService;
import com.dinnerplan.recipe.vo.RecipeCategoryVO;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;



@RestController
@RequestMapping("/v1/recipe-categories")
@RequiredArgsConstructor
public class RecipeCategoryController {

    private final RecipeCategoryService categoryService;

    @GetMapping
    public ApiResponse<List<RecipeCategoryVO>> list() {
        return ApiResponse.ok(categoryService.list(UserContext.requireUserId()));
    }

    @PostMapping
    public ApiResponse<RecipeCategoryVO> create(
            @Valid @RequestBody CreateRecipeCategoryRequest request) {
        return ApiResponse.ok(categoryService.create(UserContext.requireUserId(), request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        categoryService.delete(UserContext.requireUserId(), id);
        return ApiResponse.ok();
    }
}
