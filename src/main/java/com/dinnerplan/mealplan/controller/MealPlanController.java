package com.dinnerplan.mealplan.controller;

import com.dinnerplan.auth.UserContext;
import com.dinnerplan.common.api.ApiResponse;
import com.dinnerplan.common.api.PageResult;
import com.dinnerplan.mealplan.dto.CreateMealPlanRequest;
import com.dinnerplan.mealplan.dto.UpdateMealPlanRequest;
import com.dinnerplan.mealplan.dto.VersionRequest;
import com.dinnerplan.mealplan.service.MealPlanService;
import com.dinnerplan.mealplan.vo.MealPlanDetailVO;
import com.dinnerplan.mealplan.vo.MealPlanSummaryVO;
import jakarta.validation.Valid;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;



@RestController
@RequestMapping("/v1/meal-plans")
@RequiredArgsConstructor
public class MealPlanController {

    private final MealPlanService mealPlanService;

    @PostMapping
    public ApiResponse<MealPlanDetailVO> create(@Valid @RequestBody CreateMealPlanRequest request) {
        return ApiResponse.ok(mealPlanService.create(UserContext.requireUserId(), request));
    }

    @GetMapping
    public ApiResponse<PageResult<MealPlanSummaryVO>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(mealPlanService.list(UserContext.requireUserId(),
                status, from, to, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<MealPlanDetailVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(mealPlanService.detail(UserContext.requireUserId(), id));
    }

    @PutMapping("/{id}")
    public ApiResponse<MealPlanDetailVO> update(@PathVariable Long id,
                                                @Valid @RequestBody UpdateMealPlanRequest request) {
        return ApiResponse.ok(mealPlanService.update(UserContext.requireUserId(), id, request));
    }

    @PostMapping("/{id}/confirm")
    public ApiResponse<MealPlanDetailVO> confirm(@PathVariable Long id,
                                                 @Valid @RequestBody VersionRequest request) {
        return ApiResponse.ok(mealPlanService.confirm(UserContext.requireUserId(), id,
                request.getVersion(), request.getGenerateShoppingList()));
    }

    @PostMapping("/{id}/reopen")
    public ApiResponse<MealPlanDetailVO> reopen(@PathVariable Long id,
                                                @Valid @RequestBody VersionRequest request) {
        return ApiResponse.ok(mealPlanService.reopen(UserContext.requireUserId(), id, request.getVersion()));
    }

    @PostMapping("/{id}/complete")
    public ApiResponse<MealPlanDetailVO> complete(@PathVariable Long id,
                                                  @Valid @RequestBody VersionRequest request) {
        return ApiResponse.ok(mealPlanService.complete(UserContext.requireUserId(), id, request.getVersion()));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id,
                                    @RequestParam(required = false) Integer version) {
        mealPlanService.delete(UserContext.requireUserId(), id, version);
        return ApiResponse.ok();
    }
}
