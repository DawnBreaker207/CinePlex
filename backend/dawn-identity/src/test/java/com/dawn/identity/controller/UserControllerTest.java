package com.dawn.identity.controller;

import com.dawn.common.core.dto.response.ResponsePage;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import com.dawn.common.core.service.ImageUploadPort;
import com.dawn.common.infra.security.SecurityPolicy;
import com.dawn.identity.dto.request.UserRequest;
import com.dawn.identity.dto.response.UserResponse;
import com.dawn.identity.service.AccountPrivacyService;
import com.dawn.identity.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserControllerTest {

    @Test
    void delegatesUserCrudAndRejectsInvalidAvatars() {
        UserService userService = mock(UserService.class);
        AccountPrivacyService privacyService = mock(AccountPrivacyService.class);
        ImageUploadPort imageUpload = mock(ImageUploadPort.class);
        SecurityPolicy policy = mock(SecurityPolicy.class);

        UserController controller = new UserController(userService, privacyService, imageUpload, policy);
        UserResponse sample = new UserResponse();
        when(userService.findAll(any())).thenReturn(new ResponsePage<>());
        when(userService.findOne(1L)).thenReturn(sample);
        when(userService.findByEmail("a@b.c")).thenReturn(sample);
        when(userService.findAllByIds(List.of(1L))).thenReturn(List.of(sample));
        when(userService.updateStatus(1L, true)).thenReturn(sample);
        when(userService.update(eq(1L), any(UserRequest.class))).thenReturn(sample);

        assertThat(controller.getAll(PageRequest.of(0, 10)).getStatusCode().value()).isEqualTo(200);
        assertThat(controller.getOne(1L).getData()).isSameAs(sample);
        assertThat(controller.getEmail("a@b.c").getData()).isSameAs(sample);
        assertThat(controller.findAllByIds(List.of(1L)).getData()).hasSize(1);
        assertThat(controller.updateStatus(1L, true).getData()).isSameAs(sample);
        assertThat(controller.updateUserInfo(1L, new UserRequest()).getData()).isSameAs(sample);

        assertThatThrownBy(() -> controller.uploadAvatar(new MockMultipartFile("image", new byte[0])))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> controller.uploadAvatar(
                new MockMultipartFile("image", "big.png", "image/png", new byte[10 * 1024 * 1024 + 1])))
                .isInstanceOf(InvalidRequestException.class);
    }
}
