local challenge = redis.call('HMGET', KEYS[1], 'issueId', 'digest')
if challenge[1] ~= ARGV[1] then return 0 end
if challenge[2] == ARGV[2] then
    redis.call('DEL', KEYS[1])
    return 1
end
if redis.call('HINCRBY', KEYS[1], 'attemptsLeft', -1) <= 0 then
    redis.call('DEL', KEYS[1])
end
return 0
