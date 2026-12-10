# Securities 부하 테스트

MiniPG(LoadTest 저장소)와 같은 방식으로 측정한다.
- constant-arrival-rate 계열 실행기로, 응답이 늦어져도 요청 속도를 유지한다 (open model)
- 요청에 step 태그를 붙여 단계별 P99와 실패율을 따로 본다. 예열 구간은 기준에서 뺀다
- 4xx는 http_req_failed에 넣지 않고 `order_4xx`로 따로 센다. 5xx와 타임아웃만 실패다

## 주문 설계

| 종류 | 가격 | 결과 |
|---|---|---|
| 메이커 | 매수는 기준가 - 1~5틱, 매도는 기준가 + 1~5틱 | 체결 없이 대기 (가벼운 경로) |
| 테이커 | 매수는 기준가 + 10틱, 매도는 기준가 - 10틱 | 대기 중인 메이커와 바로 체결 (무거운 경로) |

계좌는 450개를 시드한다.
- 1~400: k6 가상 사용자(VU) 하나가 계좌 하나를 전담한다. VU는 한 번에 요청 하나만 보내므로 같은 계좌로 동시에 주문하지 않는다. 그래서 메이커와 테이커의 maxVUs 합계는 400 이하로 둔다
- 401~450: 시작 전 호가창 채우기 전용. 한 번에 보내는 50건이 모두 다른 계좌라 동시 주문 충돌이 없고, VU 계좌와 겹치지 않아 자기 주문끼리 체결되지 않는다

같은 계좌로 동시에 주문하면 낙관적 락 충돌(409 CONCURRENT_UPDATE)이 난다. 이건 서버 성능이 아니라 부하 스크립트가 만든 충돌이라서 계좌를 이렇게 나눴다. (첫 스모크에서 호가창 채우기가 409로 실패해서 알게 됐다)

- 매수와 매도 반반, 수량은 모두 1주, 종목은 LT001~LT010, 기준가 10,000원, 틱 10원
- 메이커와 테이커를 같은 속도로 보내므로 들어온 만큼 소진되어 호가창 깊이가 유지되고, 체결률이 약 50%로 고정된다
- 거래소 초기 호가 시더가 쓰는 005930은 쓰지 않는다
- 시작 전에 종목마다 매수·매도 메이커를 미리 깐다 (`PREFILL`, capacity 기본 50건)

## 합격 기준 (단계마다)

| 지표 | 기준 |
|---|---|
| 메이커, 테이커 주문 P99 | 500ms 미만 (`P99`로 변경) |
| 5xx와 타임아웃 비율 | 0.5% 미만 |
| 4xx 비율 (`order_4xx`) | 0.1% 미만. 잔고나 보유 주식이 바닥나면 빠른 4xx가 섞여 지연이 좋아 보이는 착시가 생긴다 |
| 테이커 체결 비율 (`taker_filled`) | 90% 초과. 호가창 깊이가 바닥났는지 보는 지표 |
| 전체 체결률 (불변식 검사 마지막 쿼리) | 45~55% |

## 실행 순서

```bash
# 0. 서버를 띄운다 (증권 서버가 한 번 떠야 테이블이 만들어진다)
docker compose up -d

# 1. DB 초기화와 시드
docker exec -i securities-mysql mysql -usecurities -psecurities securities < load-test/seeds/reset-securities.sql
docker exec -i exchange-mysql mysql -uexchange -pexchange exchange < load-test/seeds/reset-exchange.sql
docker compose restart exchange-server   # 메모리 호가창 비우기

# 2. 도구 확인 (초당 5건, 2분)
k6 run load-test/scenarios/smoke.js

# 3. 부하가 끝나고 20초 뒤 불변식 검사
sleep 20
docker exec -i securities-mysql mysql -usecurities -psecurities securities < load-test/checks/invariants.sql

# 4. 기준선 (매번 1번부터 다시)
k6 run load-test/scenarios/capacity.js
```

k6 결과를 Grafana에서 서버 지표와 같이 보려면 Prometheus 원격 쓰기로 보낸다.

```bash
K6_PROMETHEUS_RW_SERVER_URL=http://localhost:9090/api/v1/write \
  k6 run -o experimental-prometheus-rw load-test/scenarios/capacity.js
```

옵션: `BASE_URL`(기본 http://localhost:8081), `STEPS`(기본 10,20,40,80), `WARMUP`(2m), `RAMP`(30s), `HOLD`(3m), `P99`(500), `PREFILL`, `MAX_VUS`

## AWS에서 실행

k6는 내 Mac에서 돌리고, 결과는 AWS Prometheus로 원격 쓰기 한다. EC2에는 SSH 대신 SSM으로 명령을 보낸다.

```bash
# 0. 내 IP가 바뀌지 않았는지 확인 (infra/terraform/terraform.tfvars의 my_ip_cidr)
curl -s https://checkip.amazonaws.com

# 1. 인프라 띄우기 (EC2가 부팅하며 develop 브랜치를 받아 빌드한다. 5~10분)
terraform -chdir=infra/terraform apply

# 2. 증권 서버가 떴는지 확인
load-test/bin/aws.sh status

# 3. 초기화와 시드 → 스모크 → 20초 뒤 불변식 검사
load-test/bin/aws.sh reset
load-test/bin/aws.sh run scenarios/smoke.js
sleep 20 && load-test/bin/aws.sh check

# 4. 기준선 (매번 reset부터)
load-test/bin/aws.sh reset
load-test/bin/aws.sh run scenarios/capacity.js
sleep 20 && load-test/bin/aws.sh check

# 5. 끝나면 반드시
terraform -chdir=infra/terraform destroy
```

- k6가 잰 시간에는 내 Mac과 AWS 사이의 인터넷 왕복이 들어간다. 서버 처리 시간은 Grafana의 http.server.requests로 따로 본다.
- 측정 전에 증권 서버와 거래소가 develop의 최신 커밋으로 떠 있는지 확인한다. 이미 떠 있는 EC2는 새 커밋을 자동으로 받지 않는다.

## 불변식 검사 (checks/invariants.sql)

1~5번은 결과가 0건이어야 하고, 6~8번은 기대값과 같아야 한다.

1. 계좌의 묶인 금액 = 미체결 매수 주문의 주문가 x 남은 수량 합
2. 보유 주식의 묶인 수량 = 미체결 매도 주문의 남은 수량 합
3. 주문의 체결 수량 = 체결 내역 수량 합
4. 상태와 남은 수량이 맞는지
5. 종목별 매수 체결 수량 = 매도 체결 수량
6. 잔고 총합 그대로 (4500억 원)
7. 종목별 보유 주식 총합 그대로 (종목마다 4500만 주)
8. 남아 있는 PENDING_NEW 수 (거래소 수신 확인 여부별)

## 결과 기록

측정마다 함께 남긴다: 커밋 해시, 거래소 `worker-count`, 실제 체결률, 4xx 비율, 부하 생성기 CPU, `dropped_iterations`.
측정 결과 파일은 `results/`에 두고 커밋하지 않는다.
