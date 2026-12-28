-- 获取当前活动批次批次号
local publishBatch = redis.call("HGET", KEYS[1], "publishBatch")

-- 判断批次号是否匹配
if publishBatch ~= ARGV[1] then
    -- 批次号不匹配，返回3
    return 3
end

-- 写入活动发布
redis.call("HSET", KEYS[1], "enabled", "1")

return 1