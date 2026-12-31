#!/usr/bin/env bash
set -euo pipefail
export COMPOSE_PROJECT_NAME="hub-ci-${GITHUB_RUN_ID:?}-${GITHUB_RUN_ATTEMPT:?}"
cd english-teacher-hub-frontend
export NEXT_TELEMETRY_DISABLED=1 APP_ORIGIN=http://localhost:3000 API_BASE_URL=http://127.0.0.1:8080
# Quando só a API muda, ainda precisamos do Next para o teste integrado.
if [[ "$GITHUB_JOB" == ci-backend ]]; then
  npm ci
  npm run build
fi
npm run test:e2e:install -- --with-deps chromium

cd ../english-teacher-hub-backend
export DB_USERNAME=teacher_hub PROFESSOR_EMAIL=admin@example.invalid E2E_PRODUCTION=true
DB_PASSWORD=$(openssl rand -hex 24)
JWT_SECRET=$(openssl rand -hex 32)
PROFESSOR_PASSWORD=$(openssl rand -hex 20)
export DB_PASSWORD JWT_SECRET PROFESSOR_PASSWORD
docker compose config -q
trap 'docker compose down -v' EXIT
docker compose up -d --build --wait
sql() {
  docker compose exec -T db psql -XAt -U "$DB_USERNAME" -d teacher_hub -v ON_ERROR_STOP=1 "$@"
}
# O HTTP pode responder antes de o ApplicationRunner terminar o provisionamento.
aguardar_professor() {
  for tentativa in {1..15}; do
    if [[ $(sql -c 'SELECT count(*) FROM professor') == 1 ]]; then
      return 0
    fi
    sleep 1
  done
  return 1
}
aguardar_professor
[[ $(sql -c 'SELECT count(*) FROM aluno') == 0 ]]
docker compose up -d --no-deps --force-recreate --wait api
aguardar_professor
[[ $(sql -c "SELECT string_agg(version, ',' ORDER BY installed_rank) FROM flyway_schema_history WHERE success") == 1,2,3,4,5,6,7,8,9,10 ]]
[[ $(sql -c 'SELECT count(*) FROM aluno') == 0 ]]
[[ $(sql -c "SELECT count(*) FROM professor WHERE papel='ADMIN' AND precisa_trocar_senha") == 1 ]]
# A suíte de aulas usa apenas o docente da carga, nunca o ADMIN de bootstrap.
demo_senha=$(openssl rand -hex 20)
sql -v demo_senha="$demo_senha" < dev/alunos.sql
sql -v demo_senha="$demo_senha" < dev/alunos.sql
[[ $(sql -c 'SELECT count(*) FROM aluno') == 14 ]]
[[ $(sql -c 'SELECT count(*) FROM recorrencia') == 3 ]]
[[ $(sql -c 'SELECT count(*) FROM sessao') == 4 ]]
[[ $(sql -c 'SELECT count(*) FROM planejamento') == 1 ]]
[[ $(sql -c 'SELECT count(*) FROM registro') == 2 ]]
(
  cd ../english-teacher-hub-frontend
  unset DB_PASSWORD JWT_SECRET
  env -u PROFESSOR_PASSWORD -u PROFESSOR_EMAIL npm start &
  curl -fsS --retry 30 --retry-connrefused --retry-delay 1 "$APP_ORIGIN/login" >/dev/null
  PROFESSOR_EMAIL=demo@example.invalid PROFESSOR_PASSWORD="$demo_senha" npm run test:e2e -- alunos.spec.ts
)
