package com.kairos.common.exception;

import com.kairos.common.result.ResultCode;

/**
 * 业务异常类
 * 处理业务逻辑中出现的异常情况，传给前端
 * BusinessException
 */
public class BusinessException extends RuntimeException {

    private final ResultCode resultCode;

    /**
     * 使用错误码构造业务异常，message 取错误码自带信息
     *
     * @param resultCode 错误码
     */
    public BusinessException(ResultCode resultCode) {
        super(resultCode.getMessage());
        this.resultCode = resultCode;
    }

    /**
     * 使用错误码 + 自定义信息构造业务异常
     *
     * @param resultCode 错误码
     * @param message    自定义错误信息
     */
    public BusinessException(ResultCode resultCode, String message) {
        super(message);
        this.resultCode = resultCode;
    }

    /**
     * 获取错误码
     *
     * @return ResultCode 错误码
     */
    public ResultCode getResultCode() {
        return resultCode;
    }
}
