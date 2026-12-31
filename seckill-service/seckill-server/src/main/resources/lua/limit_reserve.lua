-- 限购额度原子预占
-- KEYS[1] limit:used  Hash  userId -> 已确认购买量
-- KEYS[2] limit:rsv   Hash  requestId -> userId|qty|STATE|ts
-- KEYS[3] limit:cnt   Hash  userId -> 预占中总量
-- ARGV[1] requestId  ARGV[2] userId  ARGV[3] qty  ARGV[4] limit
-- ARGV[5] ttlSeconds ARGV[6] nowMillis
--
-- 返回：{0, reservedQty} 预占成功（含幂等命中） / {1, used, pending, limit} 超出限购 / {-9} Key 类型异常
--
-- 说明：Redis Lua 中途运行期错误不会回滚已执行的写，因此所有写操作前先做类型与参数检查。

local usedKey = KEYS[1]
local rsvKey = KEYS[2]
local cntKey = KEYS[3]

local requestId = ARGV[1]
local userId = ARGV[2]
local qty = tonumber(ARGV[3])
local limit = tonumber(ARGV[4])
local ttl = tonumber(ARGV[5])
local now = ARGV[6]

if redis.call('TYPE', usedKey).ok ~= 'hash' then return {-9} end
if redis.call('TYPE', rsvKey).ok ~= 'hash' then return {-9} end
if redis.call('TYPE', cntKey).ok ~= 'hash' then return {-9} end
if qty == nil or qty <= 0 or limit == nil or limit <= 0 then
    return {1, 0, 0, limit or 0}
end

-- 幂等：同一 requestId 已有预占记录，直接返回当时预占的数量
local existing = redis.call('HGET', rsvKey, requestId)
if existing then
    local firstSep = string.find(existing, '|', 1, true)
    local secondSep = string.find(existing, '|', firstSep + 1, true)
    if firstSep and secondSep then
        return {0, tonumber(string.sub(existing, firstSep + 1, secondSep - 1)) or qty}
    end
    return {0, qty}
end

local used = tonumber(redis.call('HGET', usedKey, userId) or '0')
local pending = tonumber(redis.call('HGET', cntKey, userId) or '0')
if used + pending + qty > limit then
    return {1, used, pending, limit}
end

redis.call('HINCRBY', cntKey, userId, qty)
redis.call('HSET', rsvKey, requestId, userId .. '|' .. qty .. '|RESERVED|' .. now)
if ttl and ttl > 0 then
    if redis.call('TTL', cntKey) < 0 then redis.call('EXPIRE', cntKey, ttl) end
    if redis.call('TTL', rsvKey) < 0 then redis.call('EXPIRE', rsvKey, ttl) end
    if redis.call('TTL', usedKey) < 0 then redis.call('EXPIRE', usedKey, ttl) end
end
return {0, qty}
