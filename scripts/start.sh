#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -x /usr/libexec/java_home ]]; then export JAVA_HOME="$(/usr/libexec/java_home -v 21)"; export PATH="$JAVA_HOME/bin:$PATH"; fi
: "${SEED_ENCRYPTION_KEY:?请先设置 SEED_ENCRYPTION_KEY 环境变量（Base64 编码的 32 字节密钥）}"
: "${SPORTS_JWT_SECRET:?请先设置 SPORTS_JWT_SECRET（至少32字节随机字符串，与游戏种子密钥分开）}"
mkdir -p .local
mvn -q -DskipTests package
exec java -jar target/sports-meet-server.jar
