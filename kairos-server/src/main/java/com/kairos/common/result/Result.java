package com.kairos.common.result;

/**
 * 统一返回结果类
 * Result
 */
public record Result<T>(int code, String message, T data) {

    /**
     * 成功返回，携带数据
     *
     * @param data 业务数据
     * @return Result<T> 成功结果
     */
    public static <T> Result<T> ok(T data) {
        return new Result<>(ResultCode.SUCCESS.getCode(), ResultCode.SUCCESS.getMessage(), data);
    }

    /**
     * 成功返回，无数据
     *
     * @return Result<T> 成功结果，data 为 null
     */
    public static <T> Result<T> ok() {
        return ok(null);
    }

    /**
     * 失败返回，使用错误码自带的 message
     *
     * @param resultCode 错误码
     * @return Result<T> 失败结果
     */
    public static <T> Result<T> fail(ResultCode resultCode) {
        return new Result<>(resultCode.getCode(), resultCode.getMessage(), null);
    }

    /**
     * 失败返回，覆盖错误码自带的 message
     *
     * @param resultCode 错误码
     * @param message    自定义错误信息
     * @return Result<T> 失败结果
     */
    public static <T> Result<T> fail(ResultCode resultCode, String message) {
        return new Result<>(resultCode.getCode(), message, null);
    }
}
