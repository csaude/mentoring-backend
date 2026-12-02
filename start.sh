#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")"

if [ ! -f .env ]; then
  echo "Ficheiro .env não encontrado em $(pwd)" >&2
  exit 1
fi

set -a
source .env
set +a

if command -v docker &> /dev/null; then
  if ! docker ps --format '{{.Names}}' | grep -qx "mariadb10"; then
    echo "Aviso: container mariadb10 não está a correr. A arrancar..." >&2
    docker start mariadb10
  fi
fi

exec ./gradlew run
