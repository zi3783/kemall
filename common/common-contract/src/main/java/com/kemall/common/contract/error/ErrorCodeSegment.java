package com.kemall.common.contract.error;

/**
 * 服务错误码分段约定。
 */
public final class ErrorCodeSegment {

    public static final int COMMON = 40000;
    public static final int GATEWAY = 10000;
    public static final int IAM = 20000;
    public static final int PRODUCT = 30000;
    public static final int TRADE = 40000;
    public static final int CART = 43000;
    public static final int INVENTORY = 44000;
    public static final int PAY = 50000;
    public static final int FULFILL = 47000;
    public static final int MARKETING = 60000;
    public static final int AFTERSALE = 52000;
    public static final int SECKILL = 62000;

    private ErrorCodeSegment() {
    }
}
