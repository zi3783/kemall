package com.kemall.common.contract.result;

/**
 * 分页参数。
 */
public record PageQuery(long page, long size) {

    public static final long DEFAULT_PAGE = 1;
    public static final long DEFAULT_SIZE = 20;
    public static final long MAX_SIZE = 200;

    public static PageQuery of(long page, long size) {
        long p = Math.max(page, DEFAULT_PAGE);
        long s = size <= 0 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        return new PageQuery(p, s);
    }

    public long offset() {
        return (page - 1) * size;
    }
}
