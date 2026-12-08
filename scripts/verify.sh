#!/bin/bash
# 启动 OpenFeign 演示环境并采集完整实测证据
[ -f /opt/env.sh ] && source /opt/env.sh
cd "$(dirname "$0")/.."

LOGDIR=${LOGDIR:-/root/feign-logs}
mkdir -p $LOGDIR
pkill -f 'feign-server.jar' 2>/dev/null
pkill -f 'feign-client.jar' 2>/dev/null
sleep 2

echo "=== 启动下游服务（19001）==="
nohup java -jar feign-server/target/feign-server.jar --server.port=19001 > $LOGDIR/server.log 2>&1 &
echo "server pid=$!"

echo "=== 启动调用方（18083）==="
nohup java -jar feign-client/target/feign-client.jar --server.port=18083 > $LOGDIR/client.log 2>&1 &
echo "client pid=$!"

# 等待就绪
for i in $(seq 1 45); do
  sleep 2
  s=$(curl -s -o /dev/null -w "%{http_code}" http://127.0.0.1:19001/actuator/health 2>/dev/null)
  c=$(curl -s -o /dev/null -w "%{http_code}" http://127.0.0.1:18083/actuator/health 2>/dev/null)
  if [ "$s" = "200" ] && [ "$c" = "200" ]; then
    echo "两个服务均已就绪（耗时约 $((i*2)) 秒）"
    break
  fi
done

echo ""
echo "############ 1. 基本调用：按 ID 查询 ############"
curl -s http://127.0.0.1:18083/demo/user/1001; echo ""

echo ""
echo "############ 2. @RequestParam 绑定 ############"
curl -s "http://127.0.0.1:18083/demo/user/by-name?username=zhangsan"; echo ""

echo ""
echo "############ 3. 集合类型反序列化 ############"
curl -s "http://127.0.0.1:18083/demo/users?department=tech"; echo ""

echo ""
echo "############ 4. @RequestBody 序列化（POST）############"
curl -s -X POST http://127.0.0.1:18083/demo/user \
  -H "Content-Type: application/json" \
  -d '{"username":"newuser","nickname":"新人","email":"new@example.com","department":"ops"}'; echo ""

echo ""
echo "############ 5. @RequestHeader 绑定 ############"
curl -s http://127.0.0.1:18083/demo/user/1002/trace; echo ""

echo ""
echo "############ 6. 通用 Map 返回值 ############"
curl -s http://127.0.0.1:18083/demo/stats; echo ""

echo ""
echo "############ 7. 错误解码：500 ############"
curl -s "http://127.0.0.1:18083/demo/fault/error?type=500"; echo ""

echo ""
echo "############ 8. 错误解码：404 ############"
curl -s "http://127.0.0.1:18083/demo/fault/error?type=404"; echo ""

echo ""
echo "############ 9. 超时触发（readTimeout=5s，服务端 sleep 8s）############"
curl -s "http://127.0.0.1:18083/demo/fault/timeout?delayMillis=8000"; echo ""

echo ""
echo "############ 10. 无 fallback 的客户端：异常原样抛出 ############"
for i in 1 2 3; do
  echo -n "  第 $i 次: "
  curl -s "http://127.0.0.1:18083/demo/fault/circuit-breaker" | python3 -c "
import sys, json
try:
    d = json.load(sys.stdin)
    print('thrown=%s, exception=%s' % (d.get('thrown'), d.get('exceptionType')))
except Exception:
    print('parse error')
" 2>&1
done

echo ""
echo "############ 10b. 有 fallbackFactory 的客户端：降级 + 熔断器状态变化 ############"
for i in 1 2 3 4 5 6; do
  echo "--- 第 $i 次 ---"
  echo -n "  降级结果: "
  curl -s "http://127.0.0.1:18083/demo/fallback" | python3 -c "
import sys, json
try:
    d = json.load(sys.stdin)
    print('thrown=%s, isDegraded=%s, data=%s' % (d.get('thrown'), d.get('isDegraded'), d.get('data')))
except Exception:
    print('parse error')
" 2>&1
  CBID=$(curl -s http://127.0.0.1:18083/demo/circuit-breaker/ids | python3 -c "
import sys, json
ids = [i for i in json.load(sys.stdin)['ids'] if 'triggerFallback' in i]
print(ids[0] if ids else '')
")
  if [ -n "$CBID" ]; then
    echo -n "  熔断器: "
    curl -s "http://127.0.0.1:18083/demo/circuit-breaker/state?id=$CBID" | python3 -c "
import sys, json
try:
    d = json.load(sys.stdin)
    print('state=%s, failureRate=%s, failed=%s, notPermitted=%s' % (
        d.get('state'), d.get('failureRate'), d.get('numberOfFailedCalls'),
        d.get('numberOfNotPermittedCalls')))
except Exception:
    print('parse error')
" 2>&1
  fi
done

echo ""
echo "############ 10b-2. 熔断器实例名与完整参数 ############"
curl -s http://127.0.0.1:18083/demo/circuit-breaker/ids; echo ""
CBID=$(curl -s http://127.0.0.1:18083/demo/circuit-breaker/ids | python3 -c "
import sys, json
ids = [i for i in json.load(sys.stdin)['ids'] if 'triggerFallback' in i]
print(ids[0] if ids else '')
")
if [ -n "$CBID" ]; then
  curl -s "http://127.0.0.1:18083/demo/circuit-breaker/state?id=$CBID" | python3 -m json.tool 2>&1 | head -16
fi

echo ""
echo "############ 10c. 下游实际被调用的次数（验证 Retryer 不重试）############"
curl -s http://127.0.0.1:18083/demo/fault/counter; echo ""

echo ""
echo "############ 11. 下游实际收到的请求头（服务端日志）############"
grep -E "\[服务端\]" $LOGDIR/server.log | head -8

echo ""
echo "############ 12. Feign 客户端日志（Logger.Level.FULL）############"
grep -E "feign\.|-->|<--|RequestInterceptor|\[拦截器\]" $LOGDIR/client.log | head -25

echo ""
echo "############ 13. 容器中的 Feign 相关 Bean ############"
curl -s http://127.0.0.1:18083/actuator/beans | python3 -c "
import sys, json
try:
    d = json.load(sys.stdin)
    for name, c in d.get('contexts', {}).items():
        beans = c.get('beans', {})
        print('上下文:', name, ' Bean 总数:', len(beans))
        feign = sorted([k for k in beans if 'feign' in k.lower()])
        print('Feign 相关 Bean:', len(feign))
        for k in feign[:12]:
            print('   -', k)
except Exception as e:
    print('parse error:', e)
" 2>&1 | head -18

echo ""
echo "############ 14. 自定义 ErrorDecoder 的日志 ############"
grep -E "\[ErrorDecoder\]" $LOGDIR/client.log | head -4
