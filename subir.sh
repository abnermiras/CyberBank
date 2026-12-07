#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$(readlink -f "$0")")"

[ -f .env ] || { echo "Falta o .env em $PWD"; exit 1; }

docker compose up -d --wait

set -a; . ./.env; set +a

exec ./mvnw -o spring-boot:run "$@"
