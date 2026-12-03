package com.dinnerplan.upload.controller;

import com.dinnerplan.auth.UserContext;
import com.dinnerplan.common.api.ApiResponse;
import com.dinnerplan.space.service.SpaceService;
import com.dinnerplan.upload.service.CoverStorageService;
import com.dinnerplan.upload.vo.UploadVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/v1/uploads")
@RequiredArgsConstructor
public class UploadController {

    private final CoverStorageService coverStorageService;
    private final SpaceService spaceService;

    @PostMapping(value = "/recipe-cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<UploadVO> uploadRecipeCover(@RequestParam("file") MultipartFile file) {
        Long userId = UserContext.requireUserId();
        Long spaceId = spaceService.requireSpaceId(userId);
        return ApiResponse.ok(new UploadVO(coverStorageService.storeRecipeCover(spaceId, file)));
    }

    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<UploadVO> uploadAvatar(@RequestParam("file") MultipartFile file) {
        Long userId = UserContext.requireUserId();
        return ApiResponse.ok(new UploadVO(coverStorageService.storeAvatar(userId, file)));
    }
}
