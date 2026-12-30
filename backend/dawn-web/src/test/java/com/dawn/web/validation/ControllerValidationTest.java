package com.dawn.web.validation;

import com.dawn.cinema.controller.ShowtimeController;
import com.dawn.cinema.service.ShowtimeService;
import com.dawn.cinema.service.ShowtimeSummaryReadService;
import com.dawn.common.core.exception.ApiExceptionHandler;
import com.dawn.common.core.service.ImageUploadPort;
import com.dawn.common.infra.security.SecurityPolicy;
import com.dawn.identity.controller.UserController;
import com.dawn.identity.service.AccountPrivacyService;
import com.dawn.identity.service.UserService;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.executable.ExecutableValidator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.lang.reflect.Method;
import java.time.Clock;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies Jakarta Bean Validation constraints on patched batch/mutation endpoints
 * and HTTP 400 mapping via {@link ApiExceptionHandler}.
 */
@DisplayName("V-API: Patched Endpoint Input Validation Verification")
class ControllerValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
    private final ExecutableValidator execValidator = validator.forExecutables();

    @Test
    void showtimeBatchRejectsEmptyAndOversizedIdLists() throws Exception {
        ShowtimeController controller = new ShowtimeController(
                mock(ShowtimeService.class),
                mock(ShowtimeSummaryReadService.class),
                Clock.systemUTC());
        Method method = ShowtimeController.class.getMethod("findAllByIds", List.class);

        List<Long> oversized = LongStream.rangeClosed(1, 101).boxed().toList();
        assertThat(execValidator.validateParameters(controller, method, new Object[]{List.of()})).isNotEmpty();
        assertThat(execValidator.validateParameters(controller, method, new Object[]{oversized})).isNotEmpty();
        assertThat(execValidator.validateParameters(controller, method, new Object[]{List.of(1L, 2L)})).isEmpty();
    }

    @Test
    void userEndpointsRejectEmptyOversizedAndNullInputs() throws Exception {
        UserController controller = new UserController(
                mock(UserService.class),
                mock(AccountPrivacyService.class),
                mock(ImageUploadPort.class),
                mock(SecurityPolicy.class));

        Method batch = UserController.class.getMethod("findAllByIds", List.class);
        List<Long> oversized = LongStream.rangeClosed(1, 101).boxed().toList();
        assertThat(execValidator.validateParameters(controller, batch, new Object[]{List.of()})).isNotEmpty();
        assertThat(execValidator.validateParameters(controller, batch, new Object[]{oversized})).isNotEmpty();

        Method updateStatus = UserController.class.getMethod("updateStatus", Long.class, Boolean.class);
        assertThat(execValidator.validateParameters(controller, updateStatus, new Object[]{1L, null})).isNotEmpty();
        assertThat(execValidator.validateParameters(controller, updateStatus, new Object[]{1L, Boolean.TRUE})).isEmpty();

        Method updatePrefs = UserController.class.getMethod(
                "updateNotificationPreferences", com.dawn.identity.dto.response.NotificationPreferenceDto.class);
        assertThat(execValidator.validateParameters(controller, updatePrefs, new Object[]{null})).isNotEmpty();
    }

    @Test
    void apiExceptionHandlerMapsConstraintViolationTo400() throws Exception {
        ApiExceptionHandler advice = new ApiExceptionHandler(new StaticMessageSource(), Clock.systemUTC());
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new ShowtimeController(
                        mock(ShowtimeService.class),
                        mock(ShowtimeSummaryReadService.class),
                        Clock.systemUTC()))
                .setControllerAdvice(advice)
                .build();

        // Missing/invalid JSON body fails cleanly with 400 instead of 500
        mvc.perform(post("/showtime/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("not-json"))
                .andExpect(status().isBadRequest());

        UserController userController = new UserController(
                mock(UserService.class),
                mock(AccountPrivacyService.class),
                mock(ImageUploadPort.class),
                mock(SecurityPolicy.class));
        MockMvc userMvc = MockMvcBuilders.standaloneSetup(userController)
                .setControllerAdvice(advice)
                .build();
        userMvc.perform(put("/user/update/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(""))
                .andExpect(status().isBadRequest());

        // Direct handler check for ConstraintViolationException
        var response = advice
                .handlerConstraintViolationException(new ConstraintViolationException("Invalid input", java.util.Set.of()));
        assertThat(response.getStatusCode().value()).isEqualTo(400);
    }
}
