package com.kairos.common.result;

/**
 * 统一返回结果码
 * ResultCode
 */
public enum ResultCode {

    SUCCESS(0, "ok"),

    PARAM_ERROR(1001, "参数错误"),
    UNAUTHORIZED(1002, "未登录或登录已过期"),
    FORBIDDEN(1003, "无权限"),
    USERNAME_EXISTS(1004, "用户名已存在"),
    LOGIN_FAILED(1005, "用户名或密码错误"),

    PRODUCT_NOT_FOUND(2001, "商品不存在"),
    ACTIVITY_NOT_FOUND(2002, "活动不存在"),
    ACTIVITY_STATUS_INVALID(2003, "活动状态不允许该操作"),
    ACTIVITY_TIME_INVALID(2004, "活动时间非法"),
    ACTIVITY_STOCK_INVALID(2005, "活动库存非法"),
    PRODUCT_OFFLINE(2006, "商品已下架"),
    PRODUCT_STOCK_NOT_ENOUGH(2007, "商品库存不足"),

    SECKILL_NOT_STARTED(3001, "活动未开始"),
    SECKILL_ENDED(3002, "活动已结束"),
    SECKILL_SOLD_OUT(3003, "已售罄"),
    SECKILL_DUPLICATE(3004, "请勿重复购买"),
    RATE_LIMITED(3005, "操作太频繁，请稍后再试"),

    ORDER_NOT_FOUND(4001, "订单不存在"),
    ORDER_STATUS_INVALID(4002, "订单状态不允许该操作"),

    PAYMENT_CREATE_FAILED(5001, "支付创建失败"),
    PAYMENT_SIGN_INVALID(5002, "支付回调验签失败"),
    PAYMENT_AMOUNT_MISMATCH(5003, "支付金额不一致"),

    SYSTEM_ERROR(9001, "系统繁忙，请稍后再试");

    private final int code;
    private final String message;

    /**
     * 构造错误码
     *
     * @param code    错误码数字
     * @param message 错误信息
     */
    ResultCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    /**
     * 获取错误码数字
     *
     * @return int 错误码
     */
    public int getCode() {
        return code;
    }

    /**
     * 获取错误信息
     *
     * @return String 错误信息
     */
    public String getMessage() {
        return message;
    }
}
