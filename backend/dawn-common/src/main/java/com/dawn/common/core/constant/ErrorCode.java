package com.dawn.common.core.constant;

import java.text.MessageFormat;

public enum ErrorCode {

    // Movie
    MOVIE_NOT_FOUND("Movie not found"),
    MOVIE_EXISTED("Movie was existed"),

    // Reservation
    RESERVATION_NOT_FOUND("Reservation not found"),
    RESERVATION_EXISTED("Reservation existed"),
    RESERVATION_EXPIRED("Reservation expired or not existed"),
    RESERVATION_PAST_SHOWTIME("Cannot reserve seats for past showtime"),
    RESERVATION_NOT_ENOUGH_SEATS("Not enough available seats. Request: {0}, Available: {1}"),
    RESERVATION_INVALID_DATA("Invalid reservation data"),
    RESERVATION_INVALID_STATUS("Reservation is not in a confirmable state"),
    RESERVATION_ALREADY_CHECKED_IN("Ticket already checked in"),
    RESERVATION_PROCESSING("Reservation is being processed, please try again"),
    HOLD_TOO_MANY_ATTEMPTS("Too many hold attempts, please try again later"),
    RESERVATION_SEATS_NOT_FOUND_DB("Some seats not found in database"),
    SEAT_WRONG_SHOWTIME("Seats {0} do not belong to the requested showtime"),
    FAILED_STORE_SEAT("Failed to store seat information. Please try again"),
    FAILED_SEAT_LOCK("Failed to acquire seat lock, please try again"),
    SEAT_HELD_BY_ANOTHER("Seat {0} was held by another"),
    INVALID_REDIS_FORMAT("Invalid {0} format in Redis"),
    INVALID_REDIS_DATA("Info in redis not exists or error when getting that"),

    // Showtime
    SHOWTIME_NOT_FOUND("Showtime not found"),
    SHOWTIME_OVERLAP("Showtime overlaps with an existing showtime in this room"),
    SHOWTIME_CANCELED("Showtime has been canceled"),
    SHOWTIME_HAS_RESERVATIONS("Showtime cannot be deleted while it has pending or confirmed reservations"),

    // Theater
    THEATER_NOT_FOUND("Theater not found"),

    // Room
    ROOM_NOT_FOUND("Room not found"),
    ROOM_NAME_EXISTS("A room with this name already exists in the theater"),

    // Seat
    NO_SEAT_SELECTED("No seats selected in this reservation"),
    SEAT_NOT_FOUND("Seat not found"),
    SEAT_UNAVAILABLE("Seat already booked or no longer unavailable"),
    SEAT_TEMPLATE_NOT_FOUND("Seat template not found"),
    SEAT_TEMPLATE_DUPLICATE("Seat {0}{1} already exists in the room"),
    SEAT_TYPE_INVALID("Invalid seat type: {0}"),

    // Refresh Token
    REFRESH_TOKEN_NOT_FOUND("Refresh token not found"),
    REFRESH_TOKEN_EXPIRED("Refresh token was expired, Please make a new log in request"),
    REFRESH_TOKEN_REUSE_DETECTED("Refresh token reuse detected, all sessions have been revoked. Please log in again"),

    // User
    USER_NOT_FOUND("User not found"),
    USERNAME_EXISTED("Username already exists"),
    USERNAME_NOT_FOUND("Username not found"),
    EMAIL_NOT_FOUND("Email not found"),
    EMAIL_EXISTED("Email already exists"),
    PASSWORD_NOT_MATCH("Password not match"),

    // Role
    ROLE_NOT_FOUND("Role not found"),
    PERMISSION_FORBIDDEN("You don't have permission"),

    // Payment
    PAYMENT_COMPLETE("Payment already for this reservation"),
    PAYMENT_NOT_FOUND("Payment not found"),

    // Service
    INTERNAL_SERVICE_ERROR("Internal Service Error"),

    // Voucher
    VOUCHER_NOT_FOUND("Voucher not found"),
    VOUCHER_EXPIRED("Voucher has expired"),
    VOUCHER_OUT_OF_STOCK("Voucher already taken, please try again"),
    VOUCHER_CONFLICT("Voucher conflict"),
    VOUCHER_INACTIVE("Voucher is inactive"),
    VOUCHER_ALREADY_CLAIMED("Voucher already claimed"),
    VOUCHER_MAX_PER_USER("Voucher usage limit reached"),
    VOUCHER_NOT_STARTED("Voucher has not started yet"),
    VOUCHER_INVALID("Voucher is invalid or not eligible for application"),
    VOUCHER_NO_RESPONSE("No response received from Voucher system"),

    // General
    PROVIDER_NOT_SUPPORTED("Provider not supported"),
    DASHBOARD_CAN_NOT_GET_DATA("Can not get data dashboard"),
    PAYMENT_INTERNAL_ERROR("Internal Error"),
    PAYMENT_INVALID_SIGNATURE("Invalid payment signature"),
    PAYMENT_AMOUNT_MISMATCH("Payment amount mismatch"),
    PAYMENT_SEAT_MISMATCH("Seats were changed after payment"),
    CAN_NOT_FIND_USER_BY_USERNAME("Can not find this user"),
    USER_CANNOT_UPDATE_SELF("You can't update yourself"),
    PERMISSION_NOT_ENOUGH("You permission not enough (Must higher than this person)"),
    MOMO_PAYMENT_FAILED("MoMo payment failed or payUrl is null"),
    VOUCHER_ALREADY_EXISTED("This voucher already existed"),
    VOUCHER_SELF_APPROVAL("Cannot approve your own voucher"),
    VOUCHER_NOT_PENDING("Voucher is not pending approval"),
    MIN_ORDER_NOT_MET("Order total is less than minimum requirement"),
    SEAT_CAPACITY_EXCEEDED("Total seats cannot be greater than capacity of {0}"),

    // Auth / RBAC
    CANNOT_ASSIGN_ADMIN_ROLE("Cannot assign ADMIN role"),
    CANNOT_CHANGE_OWN_ROLE("Cannot change your own role"),
    CANNOT_UPDATE_ADMIN_ACCOUNT("Cannot update ADMIN account"),
    CANNOT_REMOVE_LAST_ADMIN("Cannot remove the last admin account"),
    LOGIN_TOO_MANY_ATTEMPTS("Too many login attempts, please try again later"),
    EMAIL_NOT_VERIFIED("Email not verified, please check your inbox"),
    EMAIL_VERIFICATION_INVALID("Verification link expired or invalid"),
    PASSWORD_RESET_INVALID("Password reset link expired or invalid"),
    PASSWORD_TOO_SHORT("Password must be at least 8 characters"),
    INVALID_IMAGE("Only PNG, JPEG, GIF, and WebP images are allowed"),
    IMAGE_TOO_LARGE("Image must not exceed 10MB"),
    REGISTER_TOO_MANY_ATTEMPTS("Too many registration attempts, please try again later"),
    INVALID_STATE_TRANSITION("Invalid state transition from {0} to {1}"),

    // System
    FILE_NOT_FOUND("File not found"),

    // Cinema Entry & Check-In Window (Gate Control)
    RESERVATION_CHECKIN_TOO_EARLY("Cannot check in: Showtime entry opens 30 minutes before showtime"),
    RESERVATION_CHECKIN_EXPIRED("Cannot check in: Entry window closed (more than 20 minutes past showtime)"),

    // Anti-abuse & Rate Limit
    VOUCHER_RATE_LIMITED("Too many voucher application attempts, please try again later"),
    CONFLICT_DUPLICATE_REQUEST("Request is already being processed or was already completed"),
    SERVICE_UNAVAILABLE_IDEMPOTENCY("Idempotency service temporarily unavailable, please retry"),

    // MFA (TOTP)
    MFA_REQUIRED("Two-factor authentication code is required"),
    MFA_INVALID_CODE("Invalid two-factor authentication code"),
    MFA_NOT_ENABLED("Two-factor authentication is not enabled"),
    MFA_ALREADY_ENABLED("Two-factor authentication is already enabled"),
    MFA_SETUP_REQUIRED("Two-factor authentication setup is required for privileged accounts"),

    // VietQR / Audit / Storage
    VIETQR_NOT_CONFIGURED("VietQR bank details are not configured"),
    AUDIT_CHAIN_BROKEN("Audit log hash chain verification failed"),

    // Combos & Counter Collect
    COMBO_NOT_FOUND("Combo not found"),
    COMBO_CODE_EXISTED("Combo code already exists"),
    COMBO_ORDER_NOT_FOUND("Combo order not found"),
    COMBO_ORDER_ALREADY_COLLECTED("Combo order already collected"),
    RESERVATION_ALREADY_COLLECTED("Tickets already collected at counter"),

    // Campaigns & Dynamic Pricing
    CAMPAIGN_NOT_FOUND("Campaign not found"),
    CAMPAIGN_INVALID_WINDOW("Campaign end time must be after start time"),
    PRICING_RULE_NOT_FOUND("Pricing rule not found"),
    INVALID_PRICE_CONFIG("Invalid price configuration");

    private final String template;

    ErrorCode(String template) {
        this.template = template;
    }

    public String code() {
        return name();
    }

    /**
     * Stable snake_case reason for frontends to switch on and translate locally.
     */
    public String reason() {
        return name().toLowerCase();
    }

    public String format(Object... args) {
        return args.length == 0 ? template : MessageFormat.format(template, args);
    }
}