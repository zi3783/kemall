-- =============================================================================
-- 售后服务测试数据（aftersale_db）
-- =============================================================================
-- 前置：先执行 aftersale-service/sql/aftersale_db.sql 建库建表；order_id / order_no
--       与 trade-service/sql/trade_test_data.sql 的测试订单一一对应，便于联调
--       「申请 → 审核 → 退货寄回 → 物流签收 → 验收入库 → 退款完成」全链路。
--
-- 覆盖场景（aftersale_order 状态）：
--   9901 20 审核通过   仅退款 type=1        → 可调 start-refund 发起退款编排
--   9902 110 完成      仅退款 type=1        → 退款已全额到账（含退款关联记录）
--   9903 50 退货运输中 退货退款 type=2      → 包裹已填物流，可模拟物流回调签收（主单→60）
--   9904 60 待验收     退货退款 type=2      → 包裹已签收，可调 inspect 验收（通过→80）
--   9905 110 完成      退货退款 type=2      → 全链路：签收+验收入库+退款完成
--   9906 30 审核拒绝   仅退款 type=1        → 终态（拒绝释放 Trade 占用）
--   9907 10 申请中     退货退款 type=2      → 可调 audit 审核（通过→40 等待退货）
--
-- 包裹：9921 运输中 / 9922 已签收 / 9923 已签收；轨迹：9931（运输中回调样例）。
-- 说明：本脚本不预置 outbox_message（事件由运行期链路自然写入）；trade_refund_order_id、
--       trade_refund_order_item_id、inventory_operation_no 为跨服务外部引用的测试占位值；
--       重复执行前先按主键区间清理，避免唯一键冲突。
-- =============================================================================

SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 0. 清理（幂等重跑；先子表后主表，FK 依赖顺序）
-- ---------------------------------------------------------------------------
DELETE FROM aftersale_db.aftersale_log WHERE id BETWEEN 9981 AND 9990;
DELETE FROM aftersale_db.aftersale_operation WHERE id BETWEEN 9971 AND 9980;
DELETE FROM aftersale_db.aftersale_inventory_record WHERE id BETWEEN 9961 AND 9965;
DELETE FROM aftersale_db.aftersale_refund_item WHERE id BETWEEN 9956 AND 9960;
DELETE FROM aftersale_db.aftersale_refund_record WHERE id BETWEEN 9951 AND 9955;
DELETE FROM aftersale_db.aftersale_inspection_item WHERE id BETWEEN 9941 AND 9945;
DELETE FROM aftersale_db.aftersale_inspection WHERE id BETWEEN 9936 AND 9940;
DELETE FROM aftersale_db.return_logistics_track WHERE id BETWEEN 9931 AND 9931;
DELETE FROM aftersale_db.aftersale_return_shipment_item WHERE id BETWEEN 9926 AND 9930;
DELETE FROM aftersale_db.aftersale_return_shipment WHERE id BETWEEN 9921 AND 9925;
DELETE FROM aftersale_db.aftersale_audit_record WHERE id BETWEEN 9946 AND 9950;
DELETE FROM aftersale_db.aftersale_item WHERE id BETWEEN 9911 AND 9918;
DELETE FROM aftersale_db.aftersale_order WHERE id BETWEEN 9901 AND 9907;

-- ---------------------------------------------------------------------------
-- 1. 售后主单（aftersale_order）
--    status：10申请中 20审核通过 30审核拒绝 40等待退货 50退货运输中 60待验收
--            70验收不通过 80处理中 90退款中 110完成 120取消；type：1仅退款 2退货退款
-- ---------------------------------------------------------------------------
INSERT INTO aftersale_db.aftersale_order
(id, tenant_id, shop_id, aftersale_no, order_id, order_no, user_id, currency, type, status,
 reason_code, reason_desc, reject_reason,
 apply_amount, approved_amount, refunding_amount, refunded_amount, version,
 applied_at, approved_at, completed_at, cancelled_at)
VALUES
-- 9901 仅退款审核通过：待手动发起退款编排
(9901, 9101, 9201, 'AS-TEST-0001', 9703, 'ORDER-TEST-9703', 9312, 'CNY', 1, 20,
 'QUALITY_ISSUE', '商品质量问题，申请仅退款', NULL,
 5000, 5000, 0, 0, 0,
 '2026-01-03 09:01:00.000', '2026-01-03 10:00:00.000', NULL, NULL),
-- 9902 仅退款已完成：退款全额到账
(9902, 9101, 9201, 'AS-TEST-0002', 9704, 'ORDER-TEST-9704', 9312, 'CNY', 1, 110,
 'NOT_AS_DESCRIBED', '与描述不符，申请仅退款', NULL,
 3000, 3000, 0, 3000, 0,
 '2026-01-03 09:05:00.000', '2026-01-03 09:30:00.000', '2026-01-03 11:00:00.000', NULL),
-- 9903 退货退款运输中：包裹 9921 已填物流
(9903, 9101, 9201, 'AS-TEST-0003', 9703, 'ORDER-TEST-9703', 9312, 'CNY', 2, 50,
 'SEVEN_DAYS_RETURN', '七天无理由退货', NULL,
 12000, 12000, 0, 0, 0,
 '2026-01-03 09:10:00.000', '2026-01-03 10:05:00.000', NULL, NULL),
-- 9904 退货退款待验收：包裹 9922 已签收（可验收）
(9904, 9101, 9201, 'AS-TEST-0004', 9704, 'ORDER-TEST-9704', 9312, 'CNY', 2, 60,
 'SEVEN_DAYS_RETURN', '七天无理由退货', NULL,
 8000, 8000, 0, 0, 0,
 '2026-01-03 09:15:00.000', '2026-01-03 10:10:00.000', NULL, NULL),
-- 9905 退货退款已完成：签收+验收入库+退款完成全链路
(9905, 9101, 9201, 'AS-TEST-0005', 9706, 'ORDER-TEST-9706', 9312, 'CNY', 2, 110,
 'SEVEN_DAYS_RETURN', '七天无理由退货', NULL,
 6000, 6000, 0, 6000, 0,
 '2026-01-03 09:20:00.000', '2026-01-03 10:15:00.000', '2026-01-03 12:30:00.000', NULL),
-- 9906 仅退款审核拒绝：终态
(9906, 9101, 9201, 'AS-TEST-0006', 9707, 'ORDER-TEST-9707', 9312, 'CNY', 1, 30,
 'QUALITY_ISSUE', '商品质量问题，申请仅退款', '商品无质量问题，附检测报告，拒绝退款',
 1000, 0, 0, 0, 0,
 '2026-01-03 09:25:00.000', NULL, NULL, NULL),
-- 9907 退货退款申请中：待店铺审核
(9907, 9101, 9201, 'AS-TEST-0007', 9706, 'ORDER-TEST-9706', 9312, 'CNY', 2, 10,
 'SEVEN_DAYS_RETURN', '七天无理由退货', NULL,
 9900, 0, 0, 0, 0,
 '2026-01-03 09:30:00.000', NULL, NULL, NULL);

-- ---------------------------------------------------------------------------
-- 2. 售后商品明细（aftersale_item，金额四段与主单守恒）
-- ---------------------------------------------------------------------------
INSERT INTO aftersale_db.aftersale_item
(id, tenant_id, shop_id, aftersale_id, order_item_id, sku_id,
 product_name, sku_name, sku_image, unit_price, original_amount, discount_amount, payable_amount,
 apply_qty, approved_qty, refunding_qty, refunded_qty,
 apply_amount, approved_amount, refunding_amount, refunded_amount)
VALUES
(9911, 9101, 9201, 9901, 970301, 88001, '测试商品A', '黑色 L 码', NULL, 5000, 5000, 0, 5000,
 1, 1, 0, 0, 5000, 5000, 0, 0),
(9912, 9101, 9201, 9902, 970401, 88002, '测试商品B', '白色 M 码', NULL, 3000, 3000, 0, 3000,
 1, 1, 0, 1, 3000, 3000, 0, 3000),
(9913, 9101, 9201, 9903, 970302, 88003, '测试商品C', '蓝色 XL 码', NULL, 6000, 12000, 0, 6000,
 2, 2, 0, 0, 12000, 12000, 0, 0),
(9914, 9101, 9201, 9904, 970402, 88004, '测试商品D', '灰色 S 码', NULL, 8000, 8000, 0, 8000,
 1, 1, 0, 0, 8000, 8000, 0, 0),
(9915, 9101, 9201, 9905, 970601, 88005, '测试商品E', '红色 均码', NULL, 6000, 6000, 0, 6000,
 1, 1, 0, 1, 6000, 6000, 0, 6000),
(9916, 9101, 9201, 9906, 970701, 88006, '测试商品F', '绿色 38 码', NULL, 1000, 1000, 0, 1000,
 1, 0, 0, 0, 1000, 0, 0, 0),
(9917, 9101, 9201, 9907, 970602, 88007, '测试商品G', '紫色 40 码', NULL, 9900, 9900, 0, 9900,
 1, 0, 0, 0, 9900, 0, 0, 0);

-- ---------------------------------------------------------------------------
-- 3. 退货包裹（aftersale_return_shipment + aftersale_return_shipment_item）
--    status：10待寄出 20运输中 30已签收 40物流异常 50已取消
-- ---------------------------------------------------------------------------
INSERT INTO aftersale_db.aftersale_return_shipment
(id, tenant_id, shop_id, aftersale_id, return_no, carrier_code, carrier_name, tracking_no,
 sender_name, sender_phone, receiver_name, receiver_phone, receiver_address,
 status, shipped_at, received_at)
VALUES
(9921, 9101, 9201, 9903, 'RS-TEST-0001', 'SF', '顺丰速运', 'SF-TEST-0001',
 '张三', '13800000001', '李四', '13900000001', '浙江省杭州市西湖区测试路 1 号', 20,
 '2026-01-03 11:00:00.000', NULL),
(9922, 9101, 9201, 9904, 'RS-TEST-0002', 'YTO', '圆通速递', 'YTO-TEST-0002',
 '张三', '13800000001', '李四', '13900000001', '浙江省杭州市西湖区测试路 1 号', 30,
 '2026-01-03 11:10:00.000', '2026-01-03 14:00:00.000'),
(9923, 9101, 9201, 9905, 'RS-TEST-0003', 'ZTO', '中通快递', 'ZTO-TEST-0003',
 '张三', '13800000001', '李四', '13900000001', '浙江省杭州市西湖区测试路 1 号', 30,
 '2026-01-03 11:20:00.000', '2026-01-03 14:10:00.000');

INSERT INTO aftersale_db.aftersale_return_shipment_item
(id, tenant_id, shop_id, aftersale_id, return_shipment_id, aftersale_item_id, return_qty)
VALUES
(9926, 9101, 9201, 9903, 9921, 9913, 2),
(9927, 9101, 9201, 9904, 9922, 9914, 1),
(9928, 9101, 9201, 9905, 9923, 9915, 1);

-- ---------------------------------------------------------------------------
-- 3.1 退货物流轨迹（return_logistics_track，9921 回调运输中样例）
-- ---------------------------------------------------------------------------
INSERT INTO aftersale_db.return_logistics_track
(id, tenant_id, shop_id, aftersale_id, return_shipment_id, carrier_code, tracking_no,
 status, status_desc, location, occurred_at, fingerprint)
VALUES
(9931, 9101, 9201, 9903, 9921, 'SF', 'SF-TEST-0001',
 20, '运输中：快件已到达杭州转运中心', '杭州转运中心', '2026-01-03 13:00:00.000',
 'test-fingerprint-9931-transport');

-- ---------------------------------------------------------------------------
-- 4. 审核记录（aftersale_audit_record，9901/9905 通过、9906 拒绝）
--    audit_result：1通过 2拒绝 3要求补充材料
-- ---------------------------------------------------------------------------
INSERT INTO aftersale_db.aftersale_audit_record
(id, tenant_id, shop_id, aftersale_id, audit_round, audit_result, approved_amount,
 auditor_type, auditor_id, audit_remark, created_at)
VALUES
(9948, 9101, 9201, 9901, 1, 1, 5000, 1, 9401, '测试：审核通过', '2026-01-03 10:00:00.000'),
(9949, 9101, 9201, 9905, 1, 1, 6000, 1, 9401, '测试：审核通过，寄回后验收入库', '2026-01-03 10:15:00.000'),
(9950, 9101, 9201, 9906, 1, 2, 0, 1, 9401, '测试：商品无质量问题，拒绝退款', '2026-01-03 10:20:00.000');

-- ---------------------------------------------------------------------------
-- 5. 验收记录（aftersale_inspection + aftersale_inspection_item，9905 全部通过）
--    status：10验收中 20全部通过 30部分通过 40全部不通过
-- ---------------------------------------------------------------------------
INSERT INTO aftersale_db.aftersale_inspection
(id, tenant_id, shop_id, aftersale_id, return_shipment_id, inspection_round, status,
 inspector_id, inspector_type, remark, inspected_at)
VALUES
(9937, 9101, 9201, 9905, 9923, 1, 20, 9401, 1, '测试：外观完好，验收通过', '2026-01-03 15:00:00.000');

INSERT INTO aftersale_db.aftersale_inspection_item
(id, tenant_id, shop_id, aftersale_id, inspection_id, aftersale_item_id,
 received_qty, accepted_qty, rejected_qty, reject_reason_code, reject_reason)
VALUES
(9942, 9101, 9201, 9905, 9937, 9915, 1, 1, 0, NULL, NULL);

-- ---------------------------------------------------------------------------
-- 6. 退款关联记录（aftersale_refund_record + aftersale_refund_item）
--    status 与 Trade 退款单一致：0申请中 1审核通过 2退款处理中 3成功 4失败 5关闭
-- ---------------------------------------------------------------------------
INSERT INTO aftersale_db.aftersale_refund_record
(id, tenant_id, shop_id, aftersale_id, trade_refund_order_id, refund_no, refund_amount,
 currency, status, failure_reason, completed_at)
VALUES
(9952, 9101, 9201, 9902, 790002, 'RF-TEST-9902', 3000, 'CNY', 3, NULL, '2026-01-03 11:00:00.000'),
(9953, 9101, 9201, 9905, 790003, 'RF-TEST-9905', 6000, 'CNY', 3, NULL, '2026-01-03 12:30:00.000');

INSERT INTO aftersale_db.aftersale_refund_item
(id, tenant_id, shop_id, aftersale_id, aftersale_refund_record_id, aftersale_item_id,
 trade_refund_order_item_id, refund_qty, refund_amount)
VALUES
(9957, 9101, 9201, 9902, 9952, 9912, 791002, 1, 3000),
(9958, 9101, 9201, 9905, 9953, 9915, 791003, 1, 6000);

-- ---------------------------------------------------------------------------
-- 7. 售后入库关联记录（aftersale_inventory_record，9905 验收入库成功）
--    status：0待处理 1处理中 2成功 3失败；operation_type：1退货入库
-- ---------------------------------------------------------------------------
INSERT INTO aftersale_db.aftersale_inventory_record
(id, tenant_id, shop_id, aftersale_id, aftersale_item_id, inventory_operation_no,
 operation_type, sku_id, warehouse_id, stock_owner_shop_id, quantity, status,
 failure_reason, completed_at)
VALUES
(9962, 9101, 9201, 9905, 9915, 'SO-TEST-9905', 1, 88005, 9601, 0, 1, 2, NULL,
 '2026-01-03 15:00:05.000');

-- ---------------------------------------------------------------------------
-- 8. 命令幂等记录（aftersale_operation，全部标记成功便于幂等重放验证）
--    status：0处理中 1成功 2明确失败
-- ---------------------------------------------------------------------------
INSERT INTO aftersale_db.aftersale_operation
(id, tenant_id, shop_id, aftersale_id, operation_type, idempotency_key, request_hash,
 operator_type, operator_id, status, result_code, result_message, result_payload, completed_at)
VALUES
(9971, 9101, 9201, 9901, 'APPLY', 'TEST-APPLY-9901', 'test-request-hash-9901', 1, 9312,
 1, 'OK', '成功', '{"aftersaleNo":"AS-TEST-0001"}', '2026-01-03 09:01:00.000'),
(9972, 9101, 9201, 9901, 'AUDIT', 'TEST-AUDIT-9901', 'test-request-hash-9901a', 2, 9401,
 1, 'OK', '成功', '{"aftersaleNo":"AS-TEST-0001"}', '2026-01-03 10:00:00.000'),
(9973, 9101, 9201, 9904, 'APPLY', 'TEST-APPLY-9904', 'test-request-hash-9904', 1, 9312,
 1, 'OK', '成功', '{"aftersaleNo":"AS-TEST-0004"}', '2026-01-03 09:15:00.000'),
(9974, 9101, 9201, 9904, 'CREATE_RETURN', 'TEST-CREATE-RETURN-9904', 'test-request-hash-9904c', 1, 9312,
 1, 'OK', '成功', '{"aftersaleNo":"AS-TEST-0004","returnNo":"RS-TEST-0002","returnShipmentId":9922,"status":30}', '2026-01-03 11:10:00.000'),
(9975, 9101, 9201, 9905, 'INSPECT', 'TEST-INSPECT-9905', 'test-request-hash-9905i', 2, 9401,
 1, 'OK', '成功', '{"aftersaleNo":"AS-TEST-0005","returnNo":"RS-TEST-0003","inspectionId":9937,"inspectionRound":1,"status":20}', '2026-01-03 15:00:00.000');

-- ---------------------------------------------------------------------------
-- 9. 状态变更日志（aftersale_log，时间升序）
-- ---------------------------------------------------------------------------
INSERT INTO aftersale_db.aftersale_log
(id, tenant_id, shop_id, aftersale_id, from_status, to_status, operation_type,
 operator_type, operator_id, remark, created_at)
VALUES
(9981, 9101, 9201, 9901, NULL, 10, 'APPLY', 1, 9312, '消费者提交售后申请', '2026-01-03 09:01:00.000'),
(9982, 9101, 9201, 9901, 10, 20, 'AUDIT', 2, 9401, '审核通过，等待退款编排发起', '2026-01-03 10:00:00.000'),
(9983, 9101, 9201, 9902, NULL, 10, 'APPLY', 1, 9312, '消费者提交售后申请', '2026-01-03 09:05:00.000'),
(9984, 9101, 9201, 9902, 10, 20, 'AUDIT', 2, 9401, '审核通过，自动发起退款编排', '2026-01-03 09:30:00.000'),
(9985, 9101, 9201, 9902, 20, 110, 'START_REFUND', 4, NULL, '退款单 RF-TEST-9902 成功，售后单全部退款完成', '2026-01-03 11:00:00.000'),
(9986, 9101, 9201, 9903, NULL, 10, 'APPLY', 1, 9312, '消费者提交售后申请', '2026-01-03 09:10:00.000'),
(9987, 9101, 9201, 9904, NULL, 10, 'APPLY', 1, 9312, '消费者提交售后申请', '2026-01-03 09:15:00.000'),
(9988, 9101, 9201, 9905, NULL, 10, 'APPLY', 1, 9312, '消费者提交售后申请', '2026-01-03 09:20:00.000'),
(9989, 9101, 9201, 9906, NULL, 10, 'APPLY', 1, 9312, '消费者提交售后申请', '2026-01-03 09:25:00.000'),
(9990, 9101, 9201, 9907, NULL, 10, 'APPLY', 1, 9312, '消费者提交售后申请', '2026-01-03 09:30:00.000');
