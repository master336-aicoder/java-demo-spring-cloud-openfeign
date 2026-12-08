#!/bin/bash
# 启动 OpenFeign 演示环境（下游 19001 + 调用方 18083）
[ -f /opt/env.sh ] && source /opt/env.sh
cd "$(dirname "$0")/.."

LOGDIR=${LOGDIR:-/root/feign-logs}
SERVER_PORT=${SERVER_PORT:-19001}
CLIENT_PORT=${CLIENT_PORT:-18083}
mkdir -p "$LOGDIR"

pkill -f 'feign-server.jar' 2>/dev/null
pkill -f 'feign-client.jar' 2>/dev/null
sleep 2

echo "=== 启动下游服务（$SERVER_PORT）==="
nohup java -jar feign-server/target/feign-server.jar --server.port=$SERVER_PORT \
  > "$LOGDIR/server.log" 2>&1 &
echo "server pid=$!"

echo "=== 启动调用方（$CLIENT_PORT）==="
nohup java -jar feign-client/target/feign-client.jar --server.port=$CLIENT_PORT \
  > "$LOGDIR/client.log" 2>&1 &
echo "client pid=$!"

for i in $(seq 1 45); do
  sleep 2
  s=$(curl -s -o /dev/null -w "%{http_code}" "http://127.0.0.1:$SERVER_PORT/actuator/health" 2>/dev/null)
  c=$(curl -s -o /dev/null -w "%{http_code}" "http://127.0.0.1:$CLIENT_PORT/actuator/health" 2>/dev/null)
  if [ "$s" = "200" ] && [ "$c" = "200" ]; then
    echo "两个服务均已就绪（耗时约 $((i*2)) 秒）"
    echo "日志目录: $LOGDIR"
    exit 0
  fi
done

echo "启动超时，请检查 $LOGDIR"
exit 1
