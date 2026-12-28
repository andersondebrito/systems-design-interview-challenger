-- UNTESTED Redis integration recipe: a fixed window, NOT a token bucket.
-- KEYS[1] = trusted scoped window key; ARGV[1] limit; ARGV[2] TTL seconds.
local limit=tonumber(ARGV[1])
local ttl=tonumber(ARGV[2])
if not limit or not ttl or limit<1 or ttl<1 then return redis.error_reply("invalid limits") end
local n=tonumber(redis.call('GET',KEYS[1]) or '0')
if n>=limit then return 0 end
n=redis.call('INCR',KEYS[1])
if n==1 then redis.call('EXPIRE',KEYS[1],ttl) end
return 1
