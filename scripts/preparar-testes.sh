#!/usr/bin/env bash
# Execute a partir da raiz. A primeira execução gera uma credencial exclusiva.
set -euo pipefail
umask 077
if [[ ! -e .env.sigep-test ]]; then
  (set -C; printf 'SIGEP_IT_DB_PASSWORD=%s\n' "$(openssl rand -hex 32)" > .env.sigep-test)
fi
source .env.sigep-test
[[ "$SIGEP_IT_DB_PASSWORD" =~ ^[a-f0-9]{64}$ ]]
export SIGEP_IT_DB_PASSWORD
docker compose exec -T -e SIGEP_IT_DB_PASSWORD db psql -X -q -v ON_ERROR_STOP=1 -U sigep -d sigep <<'SQL'
\getenv senha SIGEP_IT_DB_PASSWORD
SELECT format('CREATE ROLE sigep_test LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD %L', :'senha')
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname='sigep_test') \gexec
SELECT 'CREATE DATABASE sigep_test OWNER sigep_test TEMPLATE template0'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname='sigep_test') \gexec
REVOKE CONNECT ON DATABASE sigep FROM PUBLIC, sigep_test;
REVOKE CONNECT ON DATABASE sigep_test FROM PUBLIC;
SQL
