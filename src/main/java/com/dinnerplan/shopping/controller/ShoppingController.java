package com.dinnerplan.shopping.controller;

import com.dinnerplan.auth.UserContext;
import com.dinnerplan.common.api.ApiResponse;
import com.dinnerplan.shopping.dto.UpdateShoppingItemRequest;
import com.dinnerplan.shopping.service.ShoppingListService;
import com.dinnerplan.shopping.vo.ShoppingItemUpdateVO;
import com.dinnerplan.shopping.vo.ShoppingListVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;



@RestController
@RequestMapping("/v1")
@RequiredArgsConstructor
public class ShoppingController {

    private final ShoppingListService shoppingListService;

    @PostMapping("/meal-plans/{planId}/shopping-list")
    public ApiResponse<ShoppingListVO> generate(@PathVariable Long planId) {
        return ApiResponse.ok(shoppingListService.generate(UserContext.requireUserId(), planId));
    }

    @GetMapping("/shopping-lists/{id}")
    public ApiResponse<ShoppingListVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(shoppingListService.get(UserContext.requireUserId(), id));
    }

    @PatchMapping("/shopping-lists/{id}/items/{itemId}")
    public ApiResponse<ShoppingItemUpdateVO> updateItem(@PathVariable Long id,
                                                        @PathVariable Long itemId,
                                                        @Valid @RequestBody UpdateShoppingItemRequest request) {
        return ApiResponse.ok(shoppingListService.updateItem(
                UserContext.requireUserId(), id, itemId, request));
    }
}
