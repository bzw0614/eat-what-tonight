package com.dinnerplan.ingredient.controller;

import com.dinnerplan.auth.UserContext;
import com.dinnerplan.common.api.ApiResponse;
import com.dinnerplan.ingredient.dto.IngredientSaveRequest;
import com.dinnerplan.ingredient.service.IngredientService;
import com.dinnerplan.ingredient.vo.IngredientVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/v1/ingredients")
@RequiredArgsConstructor
public class IngredientController {

    private final IngredientService ingredientService;

    @GetMapping
    public ApiResponse<List<IngredientVO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category) {
        return ApiResponse.ok(ingredientService.list(UserContext.requireUserId(), keyword, category));
    }

    @PostMapping
    public ApiResponse<IngredientVO> create(@Valid @RequestBody IngredientSaveRequest request) {
        return ApiResponse.ok(ingredientService.create(UserContext.requireUserId(), request));
    }

    @PutMapping("/{id}")
    public ApiResponse<IngredientVO> update(@PathVariable Long id,
                                            @Valid @RequestBody IngredientSaveRequest request) {
        return ApiResponse.ok(ingredientService.update(UserContext.requireUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        ingredientService.delete(UserContext.requireUserId(), id);
        return ApiResponse.ok();
    }
}
