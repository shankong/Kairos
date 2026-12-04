package com.kairos.context;

/**
 * <p>
 *      当前请求的用户上下文
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public record LoginUser(Long userId, Integer role, String jti) {}

    public static void set(Long userId, Integer role, String jti) {
        HOLDER.set(new LoginUser(userId, role, jti));
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    public static Long getUserId() {
        LoginUser user = HOLDER.get();
        return user == null ? null : user.userId();
    }

    public static Integer getRole() {
        LoginUser user = HOLDER.get();
        return user == null ? null : user.role();
    }

    public static void clear() {
        HOLDER.remove();
    }
}