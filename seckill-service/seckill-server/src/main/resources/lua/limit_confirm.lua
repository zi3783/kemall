-- 限购额度确认（库存扣减成功后按实际扣减数量落账）
-- KEYS[1] limit:used  KEYS[2] limit:cnt  KEYS[3] limit:rsv
-- ARGV[1] requestId   ARGV[2] actualQty  ARGV[3] nowMillis
--
-- 返回：{0, actualQty} 确认成功（含幂等命中） / {-1} 无预占记录 / {-2} 预占已被释放

local usedKey = KEYS[1]
local cntKey = KEYS[2]
local rsvKey = KEYS[3]

local requestId = ARGV[1]
local actual = tonumber(ARGV[2])
local now = ARGV[3]

if redis.call('TYPE', rsvKey).ok ~= 'hash' then return {-1} end
local existing = redis.call('HGET', rsvKey, requestId)
if not existing then return {-1} end

local firstSep = string.find(existing, '|', 1, true)
local secondSep = string.find(existing, '|', firstSep + 1, true)
local thirdSep = string.find(existing, '|', secondSep + 1, true)
if not thirdSep then return {-1} end

local userId = string.sub(existing, 1, firstSep - 1)
local reserved = tonumber(string.sub(existing, firstSep + 1, secondSep - 1)) or 0
local state = string.sub(existing, secondSep + 1, thirdSep - 1)

if state == 'CONFIRMED' then
    return {0, reserved}
end
if state ~= 'RESERVED' then
    return {-2}
end

if actual == nil or actual < 0 then actual = 0 end
if actual > reserved then actual = reserved end

if actual > 0 then
    redis.call('HINCRBY', usedKey, userId, actual)
end
local pending = redis.call('HINCRBY', cntKey, userId, -reserved)
if pending <= 0 then
    redis.call('HDEL', cntKey, userId)
end
redis.call('HSET', rsvKey, requestId, userId .. '|' .. actual .. '|CONFIRMED|' .. now)
return {0, actual}
