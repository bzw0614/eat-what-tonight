package com.dinnerplan.fridge.controller;

import com.dinnerplan.auth.UserContext;
import com.dinnerplan.common.api.ApiResponse;
import com.dinnerplan.fridge.dto.FridgeItemCreateRequest;
import com.dinnerplan.fridge.dto.FridgeItemUpdateRequest;
import com.dinnerplan.fridge.service.FridgeService;
import com.dinnerplan.fridge.vo.FridgeItemVO;
import com.dinnerplan.fridge.vo.FridgeOverviewVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/fridge")
@RequiredArgsConstructor
public class FridgeController {

    private final FridgeService fridgeService;

    @GetMapping
    public ApiResponse<FridgeOverviewVO> overview() {
        return ApiResponse.ok(fridgeService.overview(UserContext.requireUserId()));
    }

    @PostMapping("/items")
    public ApiResponse<FridgeItemVO> create(@Valid @RequestBody FridgeItemCreateRequest request) {
        return ApiResponse.ok(fridgeService.create(UserContext.requireUserId(), request));
    }

    @PutMapping("/items/{id}")
    public ApiResponse<FridgeItemVO> update(@PathVariable Long id,
                                            @Valid @RequestBody FridgeItemUpdateRequest request) {
        return ApiResponse.ok(fridgeService.update(UserContext.requireUserId(), id, request));
    }

    @DeleteMapping("/items/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        fridgeService.delete(UserContext.requireUserId(), id);
        return ApiResponse.ok();
    }
}
