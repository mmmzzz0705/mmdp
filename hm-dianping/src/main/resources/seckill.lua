---
--- 秒杀原子脚本：库存校验 + 一人一单 + 发送异步下单消息
--- 入参：ARGV[1]=voucherId  ARGV[2]=userId  ARGV[3]=orderId
---
--1.参数列表
local voucherId = ARGV[1]
local userId = ARGV[2]
local orderId = ARGV[3]

--2.数据key（注意 key 分隔符，需与 Java 侧 RedisConstants 保持一致）
local stockKey = "seckill:stock:" .. voucherId
local orderKey = "seckill:order:" .. voucherId

--3.脚本业务
--3.1判断库存是否充足（库存 key 未初始化时按售罄处理，避免 nil 比较报错）
local stock = tonumber(redis.call('get', stockKey))
if stock == nil or stock <= 0 then
    return 1
end
--3.2判断用户是否已下单
if (redis.call('sismember', orderKey, userId) == 1) then
    return 2
end
--3.3扣减库存
redis.call('incrby', stockKey, -1)
--3.3.1 老数据没有 TTL 时补一个，避免 seckill:stock:* 永久驻留
if redis.call('ttl', stockKey) < 0 then
    redis.call('expire', stockKey, 90 * 24 * 3600)
end
--3.4记录该用户已下单
redis.call('sadd', orderKey, userId)
--3.4.1 一人一单集合设置 90 天 TTL，避免永久留存
if redis.call('ttl', orderKey) < 0 then
    redis.call('expire', orderKey, 90 * 24 * 3600)
end
--3.5发送消息到 redis stream 队列，供异步落库
redis.call('xadd', 'stream.orders', '*', 'userId', userId, 'voucherId', voucherId, 'id', orderId)
return 0
