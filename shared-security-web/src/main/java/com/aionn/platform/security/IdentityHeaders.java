package com.aionn.platform.security;

public final class IdentityHeaders {

    public static final String USER_ID = "X-User-Id";
    public static final String USER_ROLES = "X-User-Roles";
    public static final String USER_EMAIL = "X-User-Email";
    public static final String USER_PERMISSIONS = "X-User-Permissions";
    public static final String GATEWAY_SIGNATURE = "X-Gateway-Signature";

    private IdentityHeaders() {
    }
}