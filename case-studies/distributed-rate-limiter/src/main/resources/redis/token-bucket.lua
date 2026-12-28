-- One key, one atomic decision.
-- KEYS[1] bucket hash
-- ARGV[1] capacity in whole tokens
-- ARGV[2] refill in milli-tokens per second
-- ARGV[3] cost in whole tokens
-- ARGV[4] TTL seconds
-- ARGV[5] scale, milli-tokens per token
--
-- Redis TIME is the clock. Lua numbers are IEEE doubles, so every stored
-- value stays inside the exact integer range. Elapsed time is clamped.

local scale = tonumber(ARGV[5])
local capacity_tokens = tonumber(ARGV[1])
local refill = tonumber(ARGV[2])
local cost_tokens = tonumber(ARGV[3])
local ttl = tonumber(ARGV[4])

local capacity = capacity_tokens * scale
local cost = cost_tokens * scale

local clock = redis.call("TIME")
local now = tonumber(clock[1]) * 1000000 + tonumber(clock[2])

local stored = redis.call("HMGET", KEYS[1], "tokens", "ts")
local tokens = tonumber(stored[1])
local ts = tonumber(stored[2])

if tokens == nil or ts == nil then
  tokens = capacity
  ts = now
end

local elapsed = now - ts
if elapsed < 0 then
  elapsed = 0
end

local max_elapsed = ttl * 1000000
if elapsed > max_elapsed then
  elapsed = max_elapsed
end

if elapsed > 0 and refill > 0 and tokens < capacity then
  local added = math.floor((elapsed * refill) / 1000000)
  if added > 0 then
    tokens = math.min(capacity, tokens + added)
    local consumed = math.floor((added * 1000000) / refill)
    ts = ts + consumed
    if ts > now then
      ts = now
    end
  end
elseif tokens >= capacity then
  tokens = capacity
  ts = now
end

if now < ts then
  ts = ts
end

local allowed = 0
local retry = 0
if tokens >= cost then
  tokens = tokens - cost
  allowed = 1
  ts = now
else
  local missing = cost - tokens
  if refill <= 0 then
    retry = ttl
  else
    retry = math.ceil(missing / refill)
    if retry < 1 then
      retry = 1
    end
  end
end

if tokens < 0 then
  tokens = 0
end
if tokens > capacity then
  tokens = capacity
end

redis.call("HSET", KEYS[1], "tokens", tokens, "ts", ts)
redis.call("EXPIRE", KEYS[1], ttl)

local remaining = math.floor(tokens / scale)
return {allowed, remaining, retry, capacity_tokens}
