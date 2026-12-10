/**
 * 订单子域 REST 接口层：仅业务路径（/v1/...），网关 StripPrefix 后直达；
 * 方法级鉴权使用 trace:{scope}:{resource}:{action} 四段式权限码。
 */
package com.kemall.trace.order.controller;
