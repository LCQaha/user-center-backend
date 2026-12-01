-- KEYS: challenge, email cooldown, email quota, IP quota, site quota.
-- ARGV: issueId, code digest, site limit.
local function waitFor(key)
    return math.max(1, math.ceil(redis.call('PTTL', key) / 1000))
end

local retry = 0
if redis.call('EXISTS', KEYS[2]) == 1 then
    retry = waitFor(KEYS[2])
end

local limits = {5, 10, tonumber(ARGV[3])}
local windows = {86400, 600, 86400}
for i, limit in ipairs(limits) do
    local key = KEYS[i + 2]
    if tonumber(redis.call('GET', key) or '0') >= limit then
        retry = math.max(retry, waitFor(key))
    end
end
-- Success returns the challenge's Unix expiry in milliseconds; a limit returns negative retry seconds.
if retry > 0 then return -retry end

redis.call('HSET', KEYS[1], 'issueId', ARGV[1], 'digest', ARGV[2], 'attemptsLeft', 5)
redis.call('EXPIRE', KEYS[1], 300)
redis.call('SET', KEYS[2], ARGV[1], 'EX', 60)
for i, window in ipairs(windows) do
    local key = KEYS[i + 2]
    if redis.call('INCR', key) == 1 then redis.call('EXPIRE', key, window) end
end
return redis.call('PEXPIRETIME', KEYS[1])
