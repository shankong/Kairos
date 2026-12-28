-- 1. 获取当前活动的发布批次号
local publishBatch = redis.call("HGET", KEYS[1], "publishBatch")

-- 2. 判断发布批次号是否一致，不一致返回 0
if  publishBatch ~= ARGV[1] then
    return 0
end

-- 3. 删除活动信息和活动库存
redis.call("DEL", KEYS[1], KEYS[2])

-- 4. 返回 1
return 1