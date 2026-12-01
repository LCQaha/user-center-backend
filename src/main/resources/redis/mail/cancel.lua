-- 投递被拒时仅撤销对应批次。冷却和配额保留。
if redis.call('HGET', KEYS[1], 'issueId') == ARGV[1] then
    return redis.call('DEL', KEYS[1])
end
return 0
