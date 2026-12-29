package com.dawn.common.core.constant.security;

public class AuthorizationExpressions {

    private AuthorizationExpressions() {}

    // Single ADMIN role or OWNER: full system access
    public static final String ROLE_ADMIN = "@securityPolicy.hasAnyRole('ADMIN', 'OWNER')";

    // Matches frontend AdminGuard: ADMIN or OWNER allowed into /admin
    public static final String ROLE_ADMIN_OR_OWNER = "@securityPolicy.hasAnyRole('ADMIN', 'OWNER')";

    public static final String ROLE_MANAGER = "@securityPolicy.hasAnyRole('MANAGER', 'ADMIN', 'OWNER')";

    // Reports, audit log, dashboard
    public static final String CAN_VIEW_REPORTS = "@securityPolicy.hasAnyRole('MANAGER', 'ADMIN', 'OWNER')";

    // System management: users, audit
    public static final String CAN_MANAGE_SYSTEM = "@securityPolicy.hasAnyRole('ADMIN', 'OWNER')";

    // Ticket pricing, vouchers
    public static final String CAN_MANAGE_PRICING = "@securityPolicy.hasAnyRole('MANAGER', 'ADMIN', 'OWNER')";

    // Content (articles, marketing)
    public static final String CAN_MANAGE_CONTENT = "@securityPolicy.hasAnyRole('STAFF', 'MANAGER', 'ADMIN', 'OWNER')";

    // Update user — blocks self-update, higher roles only
    public static final String CAN_UPDATE_USER = "@roleSecurity.canUpdate(#id, authentication)";
}