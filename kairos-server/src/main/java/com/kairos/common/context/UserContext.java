package com.kairos.common.context;

/**
 * <p>
 *      当前请求的用户上下文
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
public final class UserContext {

    /** ThreadLocal 保存当前请求的用户，线程池复用前必须清理 */
    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    /** 当前登录用户快照：userId、role、jti */
    public record LoginUser(Long userId, Integer role, String jti) {}

    /**
     * 写入当前登录用户
     *
     * @param userId 用户 id
     * @param role   用户角色
     * @param jti    JWT 唯一编号
     */
    public static void set(Long userId, Integer role, String jti) {
        HOLDER.set(new LoginUser(userId, role, jti));
    }

    /**
     * 获取当前登录用户，未登录时返回 null
     *
     * @return LoginUser 当前用户
     */
    public static LoginUser get() {
        return HOLDER.get();
    }

    /**
     * 获取当前用户 id，未登录时返回 null
     *
     * @return Long 用户 id
     */
    public static Long getUserId() {
        LoginUser user = HOLDER.get();
        return user == null ? null : user.userId();
    }

    /**
     * 获取当前用户角色，未登录时返回 null
     *
     * @return Integer 用户角色
     */
    public static Integer getRole() {
        LoginUser user = HOLDER.get();
        return user == null ? null : user.role();
    }

    /**
     * 清理 ThreadLocal，避免线程池复用时串号
     */
    public static void clear() {
        HOLDER.remove();
    }
}
