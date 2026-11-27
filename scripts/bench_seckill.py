#!/usr/bin/env python3
"""秒杀并发压测脚本（无第三方依赖，仅用标准库）。

用法：
    set SECKILL_BASE=http://localhost:8081
    set REDIS_PASSWORD=你的redis密码
    python scripts/bench_seckill.py

做的事：
 1. 重置 Redis 库存与已下单集合（seckill:stock:{id} / seckill:order:{id}）
 2. 造 N 个模拟登录态（直接写 login:token:*，避免依赖短信）
 3. 并发调用 POST /voucher-order/seckill/{id}
 4. 输出成功/失败分布、耗时分位、Redis 剩余库存

注意：本脚本会改动本地 Redis 与数据库测试数据，请勿在生产环境执行。
"""
import json
import os
import socket
import sys
import time
import urllib.error
import urllib.request
from collections import Counter
from concurrent.futures import ThreadPoolExecutor

BASE = os.getenv('SECKILL_BASE', 'http://localhost:8081')
VOUCHER = int(os.getenv('SECKILL_VOUCHER', '2'))
N = int(os.getenv('SECKILL_CONCURRENCY', '200'))
STOCK = int(os.getenv('SECKILL_STOCK', '100'))
CONCURRENCY = int(os.getenv('SECKILL_WORKERS', '50'))
REDIS_HOST = os.getenv('REDIS_HOST', '127.0.0.1')
REDIS_PORT = int(os.getenv('REDIS_PORT', '6379'))
REDIS_PASS = os.getenv('REDIS_PASSWORD', '')


class Redis:
    """极简 RESP 客户端，避免引入 redis-py 依赖。"""

    def __init__(self):
        self.sock = socket.create_connection((REDIS_HOST, REDIS_PORT), timeout=5)
        self.fp = self.sock.makefile('rb')
        if REDIS_PASS:
            self.cmd('AUTH', REDIS_PASS)

    def cmd(self, *args):
        buf = b'*%d\r\n' % len(args)
        for a in args:
            b = str(a).encode()
            buf += b'$%d\r\n%s\r\n' % (len(b), b)
        self.sock.sendall(buf)
        line = self.fp.readline()
        kind, body = line[:1], line[1:].strip()
        if kind == b'+':
            return body.decode()
        if kind == b':':
            return int(body)
        if kind == b'$':
            n = int(body)
            return None if n == -1 else self.fp.read(n + 2)[:-2].decode(errors='replace')
        if kind == b'-':
            raise RuntimeError(body.decode())
        return body


def seckill(token):
    req = urllib.request.Request('%s/voucher-order/seckill/%d' % (BASE, VOUCHER), data=b'', method='POST')
    req.add_header('authorization', token)
    t0 = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return json.loads(resp.read().decode()), (time.perf_counter() - t0) * 1000
    except urllib.error.HTTPError as e:
        raw = e.read().decode(errors='replace')
        try:
            return json.loads(raw), (time.perf_counter() - t0) * 1000
        except Exception:
            return {'success': False, 'errorMsg': raw[:80]}, (time.perf_counter() - t0) * 1000


def pct(values, p):
    values = sorted(values)
    return values[max(0, min(len(values) - 1, int(round(p / 100.0 * len(values) + 0.5)) - 1))]


def main():
    r = Redis()
    r.cmd('DEL', 'seckill:order:%d' % VOUCHER)
    r.cmd('SET', 'seckill:stock:%d' % VOUCHER, STOCK)
    print('Redis 已重置：库存=%d' % STOCK)

    tokens = []
    for i in range(N):
        uid = 900001 + i
        token = 'bench%04d' % i
        r.cmd('HMSET', 'login:token:' + token, 'id', uid, 'nickName', 'u%d' % uid, 'icon', '')
        r.cmd('EXPIRE', 'login:token:' + token, 1800)
        tokens.append(token)

    t_start = time.perf_counter()
    with ThreadPoolExecutor(max_workers=CONCURRENCY) as pool:
        results = list(pool.map(seckill, tokens))
    elapsed = time.perf_counter() - t_start

    ok = [x for x in results if x[0].get('success')]
    fail = [x for x in results if not x[0].get('success')]
    lat = [x[1] for x in results]
    print('并发=%d 库存=%d → 成功=%d 失败=%d' % (N, STOCK, len(ok), len(fail)))
    print('失败原因: %s' % json.dumps(dict(Counter(x[0].get('errorMsg') for x in fail)), ensure_ascii=False))
    print('总耗时 %.2fs（约 %.0f req/s），P50=%.0fms P95=%.0fms max=%.0fms'
          % (elapsed, N / elapsed, pct(lat, 50), pct(lat, 95), max(lat)))
    print('Redis 剩余库存=%s，已下单用户数=%s'
          % (r.cmd('GET', 'seckill:stock:%d' % VOUCHER), r.cmd('SCARD', 'seckill:order:%d' % VOUCHER)))

    # 一人一单：同一 token 连续并发
    r.cmd('DEL', 'seckill:order:%d' % VOUCHER)
    r.cmd('SET', 'seckill:stock:%d' % VOUCHER, 10)
    r.cmd('HMSET', 'login:token:solo', 'id', 900999, 'nickName', 'solo', 'icon', '')
    with ThreadPoolExecutor(max_workers=50) as pool:
        solo = list(pool.map(lambda _: seckill('solo'), range(50)))
    solo_ok = [x for x in solo if x[0].get('success')]
    print('一人一单：同一用户并发 50 次 → 成功=%d，库存剩余=%s'
          % (len(solo_ok), r.cmd('GET', 'seckill:stock:%d' % VOUCHER)))


if __name__ == '__main__':
    sys.exit(main())
