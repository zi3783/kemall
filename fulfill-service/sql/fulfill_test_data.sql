-- =============================================================================
-- 履约服务测试数据（fulfill_db）
-- =============================================================================
-- 前置：先执行 fulfill-service/sql/fulfill_db.sql 建库建表；order_id / order_no
--       与 trade-service/sql/trade_test_data.sql 的测试订单一一对应，便于联调
--       「Trade 入账 → ORDER_PAID → 履约单 → 店铺建包裹/确认发货 → 轨迹 → 签收」链路。
--
-- 覆盖场景（fulfillment_order / fulfillment_order_item / shipment）：
--   9801 ← 9703 ORDER-TEST-9703  20 处理中   应发 2 已发 0，已建 1 件待发货包裹（占用 1）
--                                              → 剩余可分配 1；确认发货 9853 → 30 部分发货
--   9802 ← 9704 ORDER-TEST-9704  30 部分发货 应发 2 已发 1 → 再发 1 件 → 40 全部发货
--   9803 ← 9706 ORDER-TEST-9706  60 已完成   1 件已签收  → 再建包裹 → 47012
--   9804 ← 9707 ORDER-TEST-9707  70 已取消   取消 1 件   → 建包裹 → 47012
--
-- 包裹：9851 已发货（可确认签收）/ 9852 已签收 / 9853 待发货（占用数量，可确认发货）。
-- 轨迹：9851 手工录入 + 主动查询；9852 回调运输中 + 回调签收。
-- 说明：本脚本不预置 outbox_message，事件由运行期链路自然写入；
--       重复执行前先按主键区间清理，避免唯一键冲突。
-- =============================================================================

SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 0. 清理（幂等重跑；先子表后主表）
-- ---------------------------------------------------------------------------
DELETE FROM fulfill_db.logistics_track WHERE id BETWEEN 9891 AND 9900;
DELETE FROM fulfill_db.shipment_operation WHERE id BETWEEN 9881 AND 9890;
DELETE FROM fulfill_db.shipment_item WHERE id BETWEEN 9861 AND 9870;
DELETE FROM fulfill_db.shipment WHERE id BETWEEN 9851 AND 9860;
DELETE FROM fulfill_db.fulfillment_order_receiver WHERE id BETWEEN 9831 AND 9840;
DELETE FROM fulfill_db.fulfillment_order_item WHERE id BETWEEN 9811 AND 9820;
DELETE FROM fulfill_db.fulfillment_order WHERE id BETWEEN 9801 AND 9810;

-- ---------------------------------------------------------------------------
-- 1. 履约单（fulfillment_order）
--    status：10待履约 20处理中 30部分发货 40全部发货 50部分签收 60已完成 70已取消
-- ---------------------------------------------------------------------------
INSERT INTO fulfill_db.fulfillment_order
(id, tenant_id, shop_id, fulfillment_no, order_id, order_no, user_id, status,
 total_quantity, shipped_quantity, received_quantity, cancelled_quantity,
 started_at, all_shipped_at, completed_at, canceled_at, cancel_reason_type,
 cancel_reason, cancelled_by_type, cancelled_by, version, remark)
VALUES
-- 9801 处理中：已建 1 件待发货包裹（占用 1），剩余可分配 1
(9801, 9101, 9201, 'FO-TEST-0001', 9703, 'ORDER-TEST-9703', 9312, 20,
 2, 0, 0, 0, '2026-01-01 10:01:00.000', NULL, NULL, NULL, NULL,
 NULL, NULL, NULL, 0, '测试：待发货包裹占用 1 件'),
-- 9802 部分发货：应发 2 已发 1
(9802, 9101, 9201, 'FO-TEST-0002', 9704, 'ORDER-TEST-9704', 9312, 30,
 2, 1, 0, 0, '2026-01-01 11:01:00.000', NULL, NULL, NULL, NULL,
 NULL, NULL, NULL, 0, '测试：部分发货'),
-- 9803 已完成：应发 1 已发 1 已签收 1
(9803, 9101, 9201, 'FO-TEST-0003', 9706, 'ORDER-TEST-9706', 9312, 60,
 1, 1, 1, 0, '2026-01-01 09:46:00.000', '2026-01-01 09:50:00.000', '2026-01-02 09:58:00.000', NULL, NULL,
 NULL, NULL, NULL, 0, '测试：全部签收完成'),
-- 9804 已取消：发货前取消 1 件
(9804, 9101, 9201, 'FO-TEST-0004', 9707, 'ORDER-TEST-9707', 9312, 70,
 1, 0, 0, 1, '2026-01-01 13:01:00.000', NULL, NULL, '2026-01-01 13:05:00.000', 1,
 '测试：订单取消', 4, NULL, 0, '测试：已取消');

-- ---------------------------------------------------------------------------
-- 2. 履约商品明细（fulfillment_order_item）
--    order_item_id 对应 trade_db.trade_order_item.id
-- ---------------------------------------------------------------------------
INSERT INTO fulfill_db.fulfillment_order_item
(id, tenant_id, shop_id, fulfillment_order_id, order_id, order_item_id, sku_id,
 spu_name, sku_name, sku_code, sku_spec, required_quantity, shipped_quantity,
 received_quantity, cancelled_quantity)
VALUES
(9811, 9101, 9201, 9801, 9703, 9753, 9401, '测试商品-手机', '黑色 128G', 'SKU-9401',
 '{"color":"黑","storage":"128G"}', 2, 0, 0, 0),
(9812, 9101, 9201, 9802, 9704, 9754, 9402, '测试商品-耳机', '白色', 'SKU-9402',
 '{"color":"白"}', 2, 1, 0, 0),
(9813, 9101, 9201, 9803, 9706, 9756, 9401, '测试商品-手机', '黑色 128G', 'SKU-9401',
 '{"color":"黑","storage":"128G"}', 1, 1, 0, 0),
(9814, 9101, 9201, 9804, 9707, 9757, 9401, '测试商品-手机', '黑色 128G', 'SKU-9401',
 '{"color":"黑","storage":"128G"}', 1, 0, 0, 1);

-- ---------------------------------------------------------------------------
-- 3. 履约单收货地址快照（fulfillment_order_receiver）
-- ---------------------------------------------------------------------------
INSERT INTO fulfill_db.fulfillment_order_receiver
(id, tenant_id, shop_id, fulfillment_order_id, order_id, receiver_name, receiver_phone,
 country, state, city, district, address, postal_code)
VALUES
(9831, 9101, 9201, 9801, 9703, '测试收货人-A', '13800000001', 'CN', '浙江省', '杭州市', '西湖区',
 '文三路 100 号 1 幢 101 室', '310012'),
(9832, 9101, 9201, 9802, 9704, '测试收货人-B', '13800000002', 'CN', '浙江省', '宁波市', '鄞州区',
 '中山东路 200 号 2 幢 202 室', '315000'),
(9833, 9101, 9201, 9803, 9706, '测试收货人-C', '13800000003', 'CN', '江苏省', '南京市', '鼓楼区',
 '中山北路 300 号 3 幢 303 室', '210009'),
(9834, 9101, 9201, 9804, 9707, '测试收货人-D', '13800000004', 'CN', '广东省', '深圳市', '南山区',
 '科技园南路 400 号 4 幢 404 室', '518057');

-- ---------------------------------------------------------------------------
-- 4. 包裹（shipment）：9851 → 9802 已发 1 件；9852 → 9803 已签收；
--    9853 → 9801 待发货（占用 1 件，等店铺确认发货）
--    status：20待发货 30已发货 60已签收
-- ---------------------------------------------------------------------------
INSERT INTO fulfill_db.shipment
(id, tenant_id, shop_id, fulfillment_order_id, shipment_no, status, carrier_code, carrier_name,
 tracking_no, sender_name, sender_phone, sender_address, receiver_name, receiver_phone,
 receiver_country, receiver_state, receiver_city, receiver_district, receiver_address,
 receiver_postal_code, shipped_at, signed_at, signed_source, signed_by, canceled_at,
 remark, version)
VALUES
(9851, 9101, 9201, 9802, 'SH-TEST-0002', 30, 'SF', '顺丰速运',
 'SF-TEST-0002', '测试店铺', '0571-88880000', '杭州市西湖区仓库 1 号',
 '测试收货人-B', '13800000002', 'CN', '浙江省', '宁波市', '鄞州区',
 '中山东路 200 号 2 幢 202 室', '315000', '2026-01-01 11:05:00.000', NULL, NULL, NULL, NULL,
 '测试：部分发货包裹', 0),
(9852, 9101, 9201, 9803, 'SH-TEST-0003', 60, 'YTO', '圆通速递',
 'YTO-TEST-0003', '测试店铺', '0571-88880000', '杭州市西湖区仓库 1 号',
 '测试收货人-C', '13800000003', 'CN', '江苏省', '南京市', '鼓楼区',
 '中山北路 300 号 3 幢 303 室', '210009', '2026-01-01 09:50:00.000',
 '2026-01-02 09:58:00.000', 1, NULL, NULL,
 '测试：已签收包裹', 0),
(9853, 9101, 9201, 9801, 'SH-TEST-0001A', 20, NULL, NULL,
 NULL, '测试店铺', '0571-88880000', '杭州市西湖区仓库 1 号',
 '测试收货人-A', '13800000001', 'CN', '浙江省', '杭州市', '西湖区',
 '文三路 100 号 1 幢 101 室', '310012', NULL, NULL, NULL, NULL, NULL,
 '测试：待发货包裹（占用 1 件）', 0);

-- ---------------------------------------------------------------------------
-- 5. 发货商品明细（shipment_item）
-- ---------------------------------------------------------------------------
INSERT INTO fulfill_db.shipment_item
(id, tenant_id, shop_id, fulfillment_order_id, shipment_id, fulfillment_order_item_id,
 order_id, order_item_id, sku_id, sku_name, sku_spec, quantity)
VALUES
(9861, 9101, 9201, 9802, 9851, 9812, 9704, 9754, 9402, '白色', '{"color":"白"}', 1),
(9862, 9101, 9201, 9803, 9852, 9813, 9706, 9756, 9401, '黑色 128G',
 '{"color":"黑","storage":"128G"}', 1),
(9863, 9101, 9201, 9801, 9853, 9811, 9703, 9753, 9401, '黑色 128G',
 '{"color":"黑","storage":"128G"}', 1);

-- ---------------------------------------------------------------------------
-- 6. 物流轨迹（logistics_track）
--    1物流回调 2主动查询 3人工录入；provider_event_id 无服务商 ID 时存 FP:{sha256}
-- ---------------------------------------------------------------------------
INSERT INTO fulfill_db.logistics_track
(id, tenant_id, shop_id, shipment_id, carrier_code, tracking_no, provider_event_id,
 track_status, track_description, location, occurred_at, received_at, source_type, raw_payload)
VALUES
(9891, 9101, 9201, 9851, 'SF', 'SF-TEST-0002', CONCAT('FP:', REPEAT('a', 64)),
 'COLLECTED', '包裹已揽收', '杭州市西湖区揽收点', '2026-01-01 12:10:00.000',
 '2026-01-01 12:11:00.000', 3, NULL),
(9892, 9101, 9201, 9851, 'SF', 'SF-TEST-0002', CONCAT('FP:', REPEAT('b', 64)),
 'IN_TRANSIT', '运输中，已到达宁波转运中心', '宁波转运中心', '2026-01-01 17:00:00.000',
 '2026-01-01 17:01:00.000', 2, NULL),
(9893, 9101, 9201, 9852, 'YTO', 'YTO-TEST-0003', 'EVT-TEST-9852-1',
 'IN_TRANSIT', '运输中，已到达南京转运中心', '南京转运中心', '2026-01-01 15:00:00.000',
 '2026-01-01 15:01:00.000', 1,
 '{"carrierCode":"YTO","trackingNo":"YTO-TEST-0003","providerEventId":"EVT-TEST-9852-1","trackStatus":"IN_TRANSIT"}'),
(9894, 9101, 9201, 9852, 'YTO', 'YTO-TEST-0003', 'EVT-TEST-9852-2',
 'SIGNED', '已签收，签收人：本人', '南京市鼓楼区', '2026-01-02 09:58:00.000',
 '2026-01-02 09:59:00.000', 1,
 '{"carrierCode":"YTO","trackingNo":"YTO-TEST-0003","providerEventId":"EVT-TEST-9852-2","trackStatus":"SIGNED"}');

-- ---------------------------------------------------------------------------
-- 7. 发货操作幂等记录（shipment_operation）
--    1创建包裹 2确认发货 3取消包裹 4确认签收；1处理中 2成功 3明确失败
-- ---------------------------------------------------------------------------
INSERT INTO fulfill_db.shipment_operation
(id, tenant_id, shop_id, operation_type, idempotency_key, request_hash, fulfillment_order_id,
 shipment_id, status, response_snapshot, error_code, error_message, created_at, completed_at)
VALUES
(9881, 9101, 9201, 1, 'TEST-SHIP-0002', REPEAT('c', 64), 9802, 9851, 2,
 '{"fulfillmentNo":"FO-TEST-0002","shipmentNo":"SH-TEST-0002","status":30,"totalQuantity":1}',
 NULL, NULL, '2026-01-01 11:05:00.000', '2026-01-01 11:05:00.000'),
(9882, 9101, 9201, 2, 'TEST-DISPATCH-0002', REPEAT('d', 64), 9802, 9851, 2,
 '{"fulfillmentNo":"FO-TEST-0002","shipmentNo":"SH-TEST-0002","status":30,"carrierCode":"SF","trackingNo":"SF-TEST-0002","totalQuantity":1}',
 NULL, NULL, '2026-01-01 11:05:00.000', '2026-01-01 11:05:00.000'),
(9883, 9101, 9201, 4, 'TEST-RECEIVE-0003', REPEAT('e', 64), 9803, 9852, 2,
 '{"fulfillmentNo":"FO-TEST-0003","shipmentNo":"SH-TEST-0003","shipmentStatus":60,"fulfillmentStatus":60,"receivedQuantity":1}',
 NULL, NULL, '2026-01-02 09:58:00.000', '2026-01-02 09:58:00.000');
