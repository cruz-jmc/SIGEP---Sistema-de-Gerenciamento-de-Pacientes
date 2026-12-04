#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
set -a
source .env.sigep-test
set +a
cd sigep-backend
exec ./mvnw -B -Pintegration clean verify
