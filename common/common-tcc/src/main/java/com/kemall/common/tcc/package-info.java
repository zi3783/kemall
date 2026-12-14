/**
 * common-tcc：TCC 分布式事务公共模块。
 *
 * <p>本模块只做一件事：统一传递 Seata 依赖（TM/RM 自动配置、TCC 注解、
 * fence 支持、Dubbo xid 透传过滤器）。Seata 的 Dubbo 过滤器通过 SPI
 * 自动激活，xid 随 RPC 调用链自动透传，无需各服务手工配置。</p>
 *
 * <p>使用约束：</p>
 * <ul>
 *   <li>仅参与全局事务的服务（如 trace-service、inventory-service）显式引入本模块；
 *       未引入的服务不会启用 Seata，零影响。</li>
 *   <li>引入方需在 application.yaml 配置 seata.*（tx-service-group、registry 等），
 *       并设置 seata.enabled=true。</li>
 *   <li>TCC 分支必须开启 fence（@TwoPhaseBusinessAction(useTCCFence=true)），
 *       由各业务库提供 tcc_fence_log 表，框架处理空回滚/悬挂/二阶段幂等。</li>
 * </ul>
 */
package com.kemall.common.tcc;
