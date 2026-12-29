package com.dawn.catalog.service;

import com.dawn.common.core.service.ImageUploadPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CloudinaryImageUploadAdapter implements ImageUploadPort {

    private final CloudinaryService cloudinaryService;

    @Override
    public String uploadImage(byte[] content) {
        return cloudinaryService.uploadImage(content);
    }
}
