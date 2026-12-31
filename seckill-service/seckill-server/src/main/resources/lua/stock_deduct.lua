-- 单库存桶原子扣减
-- KEYS[1] stock:{A:S:B{i}}  String 可售库存
-- KEYS[2] stream:{A:S:B{i}} Stream 扣减成功事件
-- KEYS[3] deduct:{A:S:B{i}} Hash   deductId -> requestNo|bucketId|quantity|epochMilli
-- ARGV[1] deductId  ARGV[2] qty  ARGV[3] ttlSeconds  ARGV[4] deductRecord  ARGV[5] maxLen
-- ARGV[6..] Stream 字段名/值对
--
-- 返回：{0, qty} 扣减成功 / {1, qty} 幂等命中（此前已扣） / {2, stock} 桶库存不足 / {-9} Key 类型异常
--
-- 固定执行顺序：扣减库存 -> 写 Stream -> 写扣减凭证。
-- 任何一步出现运行期错误，前面的写都不会回滚，因此消费侧必须用「扣减凭证是否存在」判定扣减是否完整。

local stockKey = KEYS[1]
local streamKey = KEYS[2]
local deductKey = KEYS[3]

local deductId = ARGV[1]
local qty = tonumber(ARGV[2])
local ttl = tonumber(ARGV[3])
local record = ARGV[4]
local maxLen = ARGV[5]

if redis.call('TYPE', deductKey).ok ~= 'hash' then return {-9} end

-- 幂等优先：已有扣减凭证即视为已扣减，直接回显凭据中的实际数量
local existing = redis.call('HGET', deductKey, deductId)
if existing then
    local firstSep = string.find(existing, '|', 1, true)
    local secondSep = string.find(existing, '|', firstSep + 1, true)
    local thirdSep = string.find(existing, '|', secondSep + 1, true)
    if secondSep and thirdSep then
        return {1, tonumber(string.sub(existing, secondSep + 1, thirdSep - 1)) or qty}
    end
    return {1, qty}
end

if redis.call('TYPE', stockKey).ok ~= 'string' then return {-9} end
if redis.call('TYPE', streamKey).ok ~= 'stream' then return {-9} end
if qty == nil or qty <= 0 then return {2, 0} end

local stock = tonumber(redis.call('GET', stockKey) or '0')
if stock < qty then
    return {2, stock}
end

redis.call('DECRBY', stockKey, qty)

local fields = {}
for index = 6, #ARGV do
    fields[#fields + 1] = ARGV[index]
end
redis.call('XADD', streamKey, 'MAXLEN', '~', maxLen, '*', unpack(fields))

redis.call('HSET', deductKey, deductId, record)
if ttl and ttl > 0 then
    if redis.call('TTL', deductKey) < 0 then redis.call('EXPIRE', deductKey, ttl) end
    if redis.call('TTL', streamKey) < 0 then redis.call('EXPIRE', streamKey, ttl) end
end

return {0, qty}
