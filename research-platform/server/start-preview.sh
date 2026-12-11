#!/usr/bin/env bash
# 启动教研平台后端（H2 文件库）。若 H2 库文件不存在但存在 SQL 快照，
# 先从快照恢复再启动，这样在新容器/新会话中也能找回上一会话提交进仓库的数据。
#
# 用法：
#   research-platform/server/start-preview.sh
#
# 可选环境变量：
#   SERVER_PORT         监听端口，默认 7010
#   OPEN_RESEARCH_BASE_URL  远端只读接口地址，默认 http://127.0.0.1:1991
#   RESEARCH_OPEN_TOKEN     远端服务令牌，默认 dev-research-token
#
# 相关文件：
#   research-platform/server/db-snapshot/wisestar_research.sql  # 快照（commit 进 git）
#   research-platform/server/data/wisestar_research.mv.db       # H2 库（gitignore）

set -euo pipefail

SERVER_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
JAR="$SERVER_DIR/target/research-server.jar"
SNAP_FILE="$SERVER_DIR/db-snapshot/wisestar_research.sql"
DB_FILE="$SERVER_DIR/data/wisestar_research.mv.db"
URL='jdbc:h2:file:./data/wisestar_research;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;AUTO_SERVER=FALSE'

resolve_h2_jar() {
  if [ -n "${H2_JAR:-}" ] && [ -f "${H2_JAR}" ]; then
    echo "${H2_JAR}"
    return 0
  fi
  local found
  found="$(find "${HOME}/.m2/repository/com/h2database/h2" -name 'h2-*.jar' 2>/dev/null | sort -V | tail -1 || true)"
  if [ -n "${found}" ]; then
    echo "${found}"
    return 0
  fi
  return 1
}

if [ ! -f "$JAR" ]; then
  echo "未找到 jar，正在构建..."
  (cd "$SERVER_DIR" && mvn -q clean package -DskipTests)
fi

mkdir -p "$SERVER_DIR/data"
cd "$SERVER_DIR"

SQL_INIT_MODE=always

if [ ! -f "$DB_FILE" ]; then
  if [ -f "$SNAP_FILE" ]; then
    H2_JAR="$(resolve_h2_jar)" || {
      echo "错误：需要从快照恢复，但找不到 h2 jar。" >&2
      exit 1
    }
    echo "未发现 H2 库，正在从快照恢复: $SNAP_FILE"
    java -cp "$H2_JAR" org.h2.tools.RunScript \
      -url "$URL" -user sa -password "" -script "$SNAP_FILE"
    SQL_INIT_MODE=never
    echo "快照恢复完成。"
  else
    echo "未发现 H2 库与快照，将按种子脚本初始化全新库。"
  fi
fi

exec java -jar "$JAR" --spring.sql.init.mode="$SQL_INIT_MODE"
