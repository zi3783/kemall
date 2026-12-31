-- 主动库存补偿（扣减凭证缺失时由异常处理链路调用）
-- KEYS[1] compensate:{A:S:B{i}} Hash   deductId -> requestNo|bucketId|quantity|epochMilli
-- KEYS[2] stock:{A:S:B{i}}      String 可售库存
-- ARGV[1] deductId  ARGV[2] qty  ARGV[3] compensateRecord  ARGV[4] ttlSeconds
--
-- 返回：{0, qty} 本次补偿成功 / {1, 0} 补偿凭证已存在（幂等跳过，绝不重复返还） / {-9} Key 类型异常
--
-- 固定顺序：先写补偿凭证，再返还库存。
-- 补偿凭证写入成功但库存返还失败的场景不在此处重试，交由最终核账修复，避免重复返还造成超卖。

local compensateKey = KEYS[1]
local stockKey = KEYS[2]

local deductId = ARGV[1]
local qty = tonumber(ARGV[2])
local record = ARGV[3]
local ttl = tonumber(ARGV[4])

if redis.call('TYPE', compensateKey).ok ~= 'hash' then return {-9} end
if redis.call('HEXISTS', compensateKey, deductId) == 1 then
    return {1, 0}
end
if redis.call('TYPE', stockKey).ok ~= 'string' then return {-9} end
if qty == nil or qty <= 0 then
    return {1, 0}
end

redis.call('HSET', compensateKey, deductId, record)
redis.call('INCRBY', stockKey, qty)
if ttl and ttl > 0 then
    if redis.call('TTL', compensateKey) < 0 then redis.call('EXPIRE', compensateKey, ttl) end
end
return {0, qty}
