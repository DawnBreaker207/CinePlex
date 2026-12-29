package com.dawn.catalog.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.exception.wrapper.InternalServiceException;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import com.dawn.common.core.security.FileSignatureValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CloudinaryService {

    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024;

    @Value("${dawn.cloudinary.folderName}")
    private String folderName;

    private final Cloudinary cloudinary;

    public Map<String, Object> upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InternalServiceException("File is empty");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new InvalidRequestException(ErrorCode.IMAGE_TOO_LARGE);
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new InvalidRequestException(ErrorCode.INVALID_IMAGE);
        }
        try {
            return uploadBytes(file.getBytes());
        } catch (IOException e) {
            throw new InternalServiceException("Image upload fail", e);
        }
    }

    public String uploadImage(byte[] content) {
        Object secureUrl = uploadBytes(content).get("secure_url");
        if (!(secureUrl instanceof String url) || url.isBlank()) {
            throw new InternalServiceException("Image upload returned no secure URL");
        }
        return url;
    }

    private Map<String, Object> uploadBytes(byte[] content) {
        if (content == null || content.length == 0) {
            throw new InvalidRequestException(ErrorCode.INVALID_IMAGE);
        }
        if (content.length > MAX_FILE_SIZE) {
            throw new InvalidRequestException(ErrorCode.IMAGE_TOO_LARGE);
        }
        if (!FileSignatureValidator.isSafe(content)) {
            throw new InvalidRequestException(ErrorCode.INVALID_IMAGE);
        }
        try {
            Map<String, Object> params = ObjectUtils.asMap(
                    "folder", folderName,
                    "resource_type", "image"
            );
            return cloudinary.uploader().upload(content, params);
        } catch (IOException e) {
            throw new InternalServiceException("Image upload fail", e);
        }
    }
}
