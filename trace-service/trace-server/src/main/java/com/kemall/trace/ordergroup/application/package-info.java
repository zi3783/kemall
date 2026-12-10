/**
 * 订单组子域应用层：建组、组状态聚合回写、组取消编排（all-or-nothing 预检 + 按稳定 ID 顺序加锁）。
 */
package com.kemall.trace.ordergroup.application;
