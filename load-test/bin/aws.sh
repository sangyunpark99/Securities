#!/bin/bash
# AWS 부하 테스트 환경을 다룬다. 주소와 인스턴스 ID는 infra/terraform output에서 읽는다.
# EC2에는 SSH 대신 SSM으로 명령을 보낸다 (aws CLI 로그인 필요, 세션 매니저 플러그인은 필요 없음).
#
#   load-test/bin/aws.sh status                         # 증권 서버 health 확인, 주소 출력
#   load-test/bin/aws.sh reset                          # 증권 DB 초기화와 시드, 거래소 DB 비우기, 거래소 재시작
#   load-test/bin/aws.sh run scenarios/smoke.js         # k6 실행 (결과는 AWS Prometheus로 원격 쓰기)
#   load-test/bin/aws.sh run scenarios/capacity.js -e HOLD=2m
#   load-test/bin/aws.sh check                          # 불변식 검사
#   load-test/bin/aws.sh digest-reset                   # 증권 DB 쿼리별 통계 비우기 (부하 테스트 직전)
#   load-test/bin/aws.sh digest                         # 증권 DB에서 CPU를 많이 쓴 쿼리 (부하 테스트 직후)
#   load-test/bin/aws.sh deploy feat/x                  # 증권 서버를 그 브랜치로 다시 빌드하고 재시작 (기본 develop)
#   load-test/bin/aws.sh boot securities                # 부팅 스크립트(clone, 빌드) 진행 상황과 컨테이너 상태
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TF="$ROOT/../infra/terraform"
export AWS_REGION="${AWS_REGION:-ap-northeast-2}"

output() {
  terraform -chdir="$TF" output -json "$1" | python3 -c 'import json,sys; print(json.load(sys.stdin)[sys.argv[1]])' "$2"
}

DB_ID=$(output instance_ids db)
EXCHANGE_DB_ID=$(output instance_ids exchange_db)
EXCHANGE_ID=$(output instance_ids exchange)
SECURITIES_ID=$(output instance_ids securities)
SECURITIES_IP=$(output public_ips securities)
LOADGEN_IP=$(output public_ips loadgen)
SECURITIES_URL="http://$SECURITIES_IP:8081"

# ssm <인스턴스 ID> <셸 명령>: 명령을 보내고 끝날 때까지 기다린 뒤 결과를 출력한다
ssm() {
  local params cid
  params=$(python3 -c 'import json,sys; print(json.dumps({"commands": [sys.argv[1]]}))' "$2")
  cid=$(aws ssm send-command --instance-ids "$1" --document-name AWS-RunShellScript \
        --parameters "$params" --query Command.CommandId --output text)
  # aws ssm wait는 100초에서 포기하므로, 빌드처럼 오래 걸리는 명령을 위해 끝날 때까지 직접 기다린다
  while :; do
    case "$(aws ssm get-command-invocation --command-id "$cid" --instance-id "$1" --query Status --output text 2>/dev/null || echo Pending)" in
      Pending|InProgress|Delayed) sleep 5 ;;
      *) break ;;
    esac
  done
  aws ssm get-command-invocation --command-id "$cid" --instance-id "$1" \
      --query '[Status, StandardOutputContent, StandardErrorContent]' --output text \
    | grep -v 'Using a password on the command line'
}

# sql <인스턴스 ID> <deploy 폴더> <사용자(=비밀번호)> <DB> <SQL 파일>: 그 인스턴스의 mysql 컨테이너에서 실행한다
sql() {
  local b64
  b64=$(base64 < "$5" | tr -d '\n')
  ssm "$1" "cd /opt/securities/deploy/$2 && echo $b64 | base64 -d | docker compose exec -T mysql mysql -t -u$3 -p$3 $4"
}

wait_securities() {
  for _ in $(seq 1 60); do
    curl -sf "$SECURITIES_URL/actuator/health" > /dev/null && return 0
    sleep 5
  done
  echo "증권 서버가 5분 안에 뜨지 않았다: $SECURITIES_URL" >&2
  return 1
}

case "${1:-}" in
  status)
    echo "증권 서버: $SECURITIES_URL"
    echo "Grafana:   http://$LOADGEN_IP:3000"
    curl -s "$SECURITIES_URL/actuator/health" || echo "응답 없음"
    echo
    ;;
  reset)
    wait_securities
    echo "== 증권 DB 초기화와 시드"
    sql "$DB_ID" db securities securities "$ROOT/seeds/reset-securities.sql"
    echo "== 거래소 DB 비우기"
    sql "$EXCHANGE_DB_ID" exchange-db exchange exchange "$ROOT/seeds/reset-exchange.sql"
    echo "== 거래소 재시작 (메모리 호가창 비우기)"
    ssm "$EXCHANGE_ID" 'cd /opt/securities/deploy/exchange && docker compose restart exchange-server && for i in $(seq 1 60); do curl -sf localhost:8080/actuator/health && exit 0; sleep 2; done; exit 1'
    ;;
  run)
    shift
    wait_securities
    cd "$ROOT"
    K6_PROMETHEUS_RW_SERVER_URL="http://$LOADGEN_IP:9090/api/v1/write" \
      k6 run -o experimental-prometheus-rw -e BASE_URL="$SECURITIES_URL" "$@"
    ;;
  check)
    sql "$DB_ID" db securities securities "$ROOT/checks/invariants.sql"
    ;;
  digest-reset)
    sql "$DB_ID" db root securities "$ROOT/checks/digest-reset.sql"
    ;;
  digest)
    sql "$DB_ID" db root securities "$ROOT/checks/digest-top.sql"
    ;;
  deploy)
    branch="${2:-develop}"
    echo "== 증권 서버를 ${branch} 브랜치로 다시 빌드하고 재시작"
    ssm "$SECURITIES_ID" "set -e; cd /opt/securities; git fetch origin; git checkout -B $branch origin/$branch; git log --oneline -1; cd deploy/securities; rm -f compose.override.yaml; cid=\$(docker ps -q --filter label=com.docker.compose.service=securities-server); test -n \"\$cid\"; export JWT_SECRET=\$(docker inspect -f '{{range .Config.Env}}{{println .}}{{end}}' \$cid | sed -n 's/^JWT_SECRET=//p'); test -n \"\$JWT_SECRET\"; docker compose build -q securities-server; docker compose up -d securities-server"
    wait_securities
    echo "== 증권 서버 health OK"
    ;;
  boot)
    ssm "$(output instance_ids "${2:-securities}")" 'tail -n 25 /var/log/cloud-init-output.log; echo ---; docker ps -a --format "{{.Names}} {{.Status}}"; for c in $(docker ps -a --format "{{.Names}}" | grep -v -e exporter -e mysql); do echo "--- $c (마지막 로그)"; docker logs --tail 15 "$c" 2>&1; done'
    ;;
  *)
    sed -n '2,14p' "$0"
    exit 1
    ;;
esac
