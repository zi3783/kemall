-- 限购额度释放（仅在确定没有发生库存扣减时调用）
-- KEYS[1] limit:cnt  KEYS[2] limit:rsv
-- ARGV[1] requestId  ARGV[2] nowMillis
--
-- 返回：{0, releasedQty} 已释放（含幂等命中） / {1, 0} 预占已确认，拒绝释放 / {2, 0} 无预占记录

local cntKey = KEYS[1]
local rsvKey = KEYS[2]

local requestId = ARGV[1]
local now = ARGV[2]

if redis.call('TYPE', rsvKey).ok ~= 'hash' then return {2, 0} end
local existing = redis.call('HGET', rsvKey, requestId)
if not existing then return {2, 0} end

local firstSep = string.find(existing, '|', 1, true)
local secondSep = string.find(existing, '|', firstSep + 1, true)
local thirdSep = string.find(existing, '|', secondSep + 1, true)
if not thirdSep then return {2, 0} end

local userId = string.sub(existing, 1, firstSep - 1)
local reserved = tonumber(string.sub(existing, firstSep + 1, secondSep - 1)) or 0
local state = string.sub(existing, secondSep + 1, thirdSep - 1)

if state == 'RELEASED' then
    return {0, 0}
end
if state ~= 'RESERVED' then
    return {1, 0}
end

local pending = redis.call('HINCRBY', cntKey, userId, -reserved)
if pending <= 0 then
    redis.call('HDEL', cntKey, userId)
end
redis.call('HSET', rsvKey, requestId, userId .. '|' .. reserved .. '|RELEASED|' .. now)
return {0, reserved}
