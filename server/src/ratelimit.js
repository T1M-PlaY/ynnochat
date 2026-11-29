import { config } from './config.js';

const buckets = new Map();

export function clientIp(req) {
  if (config.trustProxy) {
    const forwarded = req.headers['x-forwarded-for'];
    if (typeof forwarded === 'string' && forwarded.length) {
      return forwarded.split(',')[0].trim();
    }
  }
  return req.socket.remoteAddress || 'unknown';
}

export function rateLimit(key, limit, windowMs) {
  const current = Date.now();
  let bucket = buckets.get(key);
  if (!bucket || bucket.resetAt <= current) {
    bucket = { count: 0, resetAt: current + windowMs };
    buckets.set(key, bucket);
  }
  bucket.count += 1;
  if (bucket.count > limit) {
    return { ok: false, retryAfter: Math.ceil((bucket.resetAt - current) / 1000) };
  }
  return { ok: true, remaining: limit - bucket.count };
}

setInterval(() => {
  const current = Date.now();
  for (const [key, bucket] of buckets) {
    if (bucket.resetAt <= current) buckets.delete(key);
  }
}, 5 * 60 * 1000).unref();
