package com.dawn.booking.exception;

import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.exception.ApiException;
import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * Business failure of a booking operation.
 * <p>
 * {@code permanent} answers the only question an asynchronous caller (e.g. the payment-completed
 * listener) needs: would retrying the same input ever succeed? Classifying by exception type
 * ({@code instanceof IllegalStateException} ...) broke whenever a throw site changed its type.
 */
@Getter
public class BookingException extends ApiException {

    private final boolean permanent;

    private BookingException(ErrorCode code, HttpStatus status, boolean permanent, Object... args) {
        super(code, status, args);
        this.permanent = permanent;
    }

    /** Retrying cannot help: wrong state, seats gone, amount mismatch, ... */
    public static BookingException permanent(ErrorCode code, HttpStatus status, Object... args) {
        return new BookingException(code, status, true, args);
    }

    /** Transient contention: the same call may succeed shortly. */
    public static BookingException retryable(ErrorCode code, HttpStatus status, Object... args) {
        return new BookingException(code, status, false, args);
    }
}
