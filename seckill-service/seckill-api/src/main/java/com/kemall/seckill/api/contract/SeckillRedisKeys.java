package com.kemall.seckill.api.contract;

/**
 * 秒杀 Redis Key 契约（seckill-service 写入，trade / 消息中心 / 核账读取，变更必须两端同步）。
 *
 * <h3>一、Key 规则</h3>
 * <p>库存按「活动 + 秒杀商品」拆分为多个库存桶，{@code A=activityId}，{@code S=seckillSkuId}，
 * {@code i=bucketId}（0 起）。Redis Cluster 下同一 Lua 脚本涉及的 Key 必须同槽，因此用 Hash Tag 收敛：</p>
 * <pre>
 * 库存桶槽 {A:S:B{i}}
 *   stock:{A:S:B0}       String  可售库存（Lua DECRBY / INCRBY；纯数字字符串）
 *   capacity:{A:S:B0}    String  初始库存（预热写入，核账基准；纯数字字符串）
 *   stream:{A:S:B0}      Stream  扣减成功事件流（字段见 {@link #STREAM_FIELD_*}）
 *   deduct:{A:S:B0}      Hash    deductId -> 扣减凭证（成功扣减的唯一凭证）
 *   compensate:{A:S:B0}  Hash    deductId -> 补偿凭证（主动补偿先写凭证再返还库存）
 *
 * 限购槽 {A:S:L{n}}（{@code n = crc32(userId) % lockSlots}，lockSlots 固定 256，扩容不影响路由正确性）
 *   limit:{A:S:L3}:used  Hash    userId -> 已确认购买量
 *   limit:{A:S:L3}:rsv   Hash    requestId -> userId|qty|RESERVED|ts（状态 RESERVED/CONFIRMED/RELEASED）
 *   limit:{A:S:L3}:cnt   Hash    userId -> 预占中总量（used + cnt + qty <= limit）
 *
 * 全局（不做多 Key 原子操作，无需同槽）
 *   seckill:route:{A:S}         String  库存桶轮询游标（INCR）
 *   seckill:req:{requestNo}     String  请求状态，见 {@link SeckillRequestStatus}
 *   seckill:req:{requestNo}:detail Hash 请求明细：activityId/seckillSkuId/skuId/quantity/bucketId/message/updatedAt
 *   seckill:sku:{seckillSkuId}  Hash    秒杀商品快照（trade 依赖，字段名不可改）
 *   seckill:streams             Set     本服务写入过的 Stream Key 集合（核账/消费侧扫描入口）
 * </pre>
 *
 * <h3>二、编解码约定</h3>
 * <p>trade 侧用 Redisson 默认 codec（Kryo5）读取，因此 <b>{@code seckill:req:*} 与 {@code seckill:sku:*}
 * 必须用默认 codec 写入</b>；其余全部用 {@code StringCodec} 写入，保证 Lua 脚本、redis-cli、核账脚本可直接读写。</p>
 *
 * <h3>三、扣减凭证格式</h3>
 * <p>{@code deduct:{A:S:B0}} / {@code compensate:{A:S:B0}} 的 field 为 {@code deductId = requestNo-B{i}}，
 * value 为固定四段竖线分隔文本：{@code requestNo|bucketId|quantity|epochMilli}。</p>
 *
 * <h3>四、库存守恒</h3>
 * <p>核账口径：{@code capacity - Σdeduct = stock}。补偿只在扣减凭证缺失时触发，
 * 不产生 deduct 记录，因此补偿不需要作为独立扣减项参与等式。</p>
 */
public final class SeckillRedisKeys {

    /* ---------------- 全局 Key ---------------- */

    /** 请求状态 Key 前缀（trade 侧同名契约，勿改） */
    public static final String REQUEST_KEY_PREFIX = "seckill:req:";

    /** 秒杀商品快照 Key 前缀（trade 侧同名契约，勿改） */
    public static final String SKU_KEY_PREFIX = "seckill:sku:";

    /** 库存桶轮询游标 Key 前缀 */
    public static final String ROUTE_KEY_PREFIX = "seckill:route:";

    /** Stream Key 集合 */
    public static final String STREAMS_SET_KEY = "seckill:streams";

    /* ---------------- 限购 Hash 字段/状态 ---------------- */

    public static final String LIMIT_STATE_RESERVED = "RESERVED";

    public static final String LIMIT_STATE_CONFIRMED = "CONFIRMED";

    public static final String LIMIT_STATE_RELEASED = "RELEASED";

    /* ---------------- Stream 字段名（消息中心据此转 Kafka） ---------------- */

    public static final String STREAM_FIELD_REQUEST_NO = "requestNo";

    public static final String STREAM_FIELD_DEDUCT_ID = "deductId";

    public static final String STREAM_FIELD_BUCKET_ID = "bucketId";

    public static final String STREAM_FIELD_TENANT_ID = "tenantId";

    public static final String STREAM_FIELD_SHOP_ID = "shopId";

    public static final String STREAM_FIELD_USER_ID = "userId";

    public static final String STREAM_FIELD_ACTIVITY_ID = "activityId";

    public static final String STREAM_FIELD_SECKILL_SKU_ID = "seckillSkuId";

    public static final String STREAM_FIELD_SKU_ID = "skuId";

    public static final String STREAM_FIELD_QUANTITY = "quantity";

    /* ---------------- 快照 Hash 字段名 ---------------- */

    public static final String SNAPSHOT_FIELD_TENANT_ID = "tenantId";

    public static final String SNAPSHOT_FIELD_SHOP_ID = "shopId";

    public static final String SNAPSHOT_FIELD_ACTIVITY_ID = "activityId";

    public static final String SNAPSHOT_FIELD_SECKILL_SKU_ID = "seckillSkuId";

    public static final String SNAPSHOT_FIELD_SKU_ID = "skuId";

    public static final String SNAPSHOT_FIELD_SPU_ID = "spuId";

    public static final String SNAPSHOT_FIELD_SKU_NAME = "skuName";

    public static final String SNAPSHOT_FIELD_PRICE = "price";

    public static final String SNAPSHOT_FIELD_ORIGIN_PRICE = "originPrice";

    public static final String SNAPSHOT_FIELD_CURRENCY = "currency";

    public static final String SNAPSHOT_FIELD_START_AT = "startAt";

    public static final String SNAPSHOT_FIELD_END_AT = "endAt";

    public static final String SNAPSHOT_FIELD_STATUS = "status";

    public static final String SNAPSHOT_FIELD_LIMIT_PER_USER = "limitPerUser";

    public static final String SNAPSHOT_FIELD_BUCKET_COUNT = "bucketCount";

    /** 秒杀商品快照中的状态：启用（trade 侧只认可售窗口内的 1） */
    public static final String SNAPSHOT_STATUS_ENABLED = "1";

    /** 秒杀商品快照中的状态：停用 */
    public static final String SNAPSHOT_STATUS_DISABLED = "2";

    /* ---------------- 请求明细字段名 ---------------- */

    public static final String DETAIL_FIELD_ACTIVITY_ID = "activityId";

    public static final String DETAIL_FIELD_SECKILL_SKU_ID = "seckillSkuId";

    public static final String DETAIL_FIELD_SKU_ID = "skuId";

    public static final String DETAIL_FIELD_QUANTITY = "quantity";

    public static final String DETAIL_FIELD_BUCKET_ID = "bucketId";

    public static final String DETAIL_FIELD_MESSAGE = "message";

    public static final String DETAIL_FIELD_UPDATED_AT = "updatedAt";

    private SeckillRedisKeys() {
    }

    /* ---------------- Key 构造 ---------------- */

    public static String requestKey(String requestNo) {
        return REQUEST_KEY_PREFIX + requestNo;
    }

    public static String requestDetailKey(String requestNo) {
        return REQUEST_KEY_PREFIX + requestNo + ":detail";
    }

    public static String skuSnapshotKey(long seckillSkuId) {
        return SKU_KEY_PREFIX + seckillSkuId;
    }

    public static String routeKey(long activityId, long seckillSkuId) {
        return ROUTE_KEY_PREFIX + "{" + activityId + ":" + seckillSkuId + "}";
    }

    /**
     * 限购槽 Hash Tag：同一用户稳定路由到同一槽（lockSlots 固定，不随扩缩容变化）。
     */
    public static String limitTag(long activityId, long seckillSkuId, int slot) {
        return "{" + activityId + ":" + seckillSkuId + ":L" + slot + "}";
    }

    public static String limitUsedKey(String limitTag) {
        return "limit:" + limitTag + ":used";
    }

    public static String limitReservationKey(String limitTag) {
        return "limit:" + limitTag + ":rsv";
    }

    public static String limitCountKey(String limitTag) {
        return "limit:" + limitTag + ":cnt";
    }

    /**
     * 库存桶 Hash Tag：同一桶的 stock/stream/deduct/compensate 必须同槽。
     */
    public static String bucketTag(long activityId, long seckillSkuId, int bucketId) {
        return "{" + activityId + ":" + seckillSkuId + ":B" + bucketId + "}";
    }

    public static String stockKey(String bucketTag) {
        return "stock:" + bucketTag;
    }

    public static String capacityKey(String bucketTag) {
        return "capacity:" + bucketTag;
    }

    public static String streamKey(String bucketTag) {
        return "stream:" + bucketTag;
    }

    public static String deductKey(String bucketTag) {
        return "deduct:" + bucketTag;
    }

    public static String compensateKey(String bucketTag) {
        return "compensate:" + bucketTag;
    }

    /**
     * 扣减幂等号：请求号 + 桶序号，同一请求在同一桶内重试复用同一幂等号。
     */
    public static String deductId(String requestNo, int bucketId) {
        return requestNo + "-B" + bucketId;
    }

    /**
     * 扣减/补偿凭证的 value 格式：{@code requestNo|bucketId|quantity|epochMilli}。
     */
    public static String deductRecord(String requestNo, int bucketId, int quantity, long epochMilli) {
        return requestNo + "|" + bucketId + "|" + quantity + "|" + epochMilli;
    }
}
