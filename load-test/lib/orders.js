import http from 'k6/http';
import { check } from 'k6';
import { Rate } from 'k6/metrics';
import exec from 'k6/execution';

export const BASE_URL = __ENV.BASE_URL || 'http://localhost:8081';

// 거래소 초기 호가 시더가 쓰는 005930과 겹치지 않는 종목만 쓴다
export const STOCKS = Array.from({ length: 10 }, (_, i) => `LT${String(i + 1).padStart(3, '0')}`);
const BASE_PRICE = 10000;
const TICK = 10;
const MAKER_MAX_LEVEL = 5;   // 메이커는 기준가에서 1~5틱 떨어진 곳에 대기
const TAKER_CROSS = 10;      // 테이커는 기준가에서 10틱 넘어선 가격으로 내서 바로 체결

const PASSWORD = 'loadtest1234!';
// 가상 사용자(VU) 하나가 계좌 하나를 전담한다. VU는 한 번에 요청 하나만 보내므로 같은 계좌로 동시에 주문하지 않는다.
// 같은 계좌로 동시에 주문하면 낙관적 락 충돌(409 CONCURRENT_UPDATE)이 나는데, 이건 서버 성능이 아니라 부하 스크립트가 만든 충돌이다.
export const VU_ACCOUNTS = 400;
const VU_IDS = range(1, VU_ACCOUNTS);
// 호가창 채우기 전용 계좌. VU 계좌와 겹치지 않아 자기 주문끼리 체결되지 않는다.
const PREFILL_IDS = range(401, 450);

// 4xx는 http_req_failed에 넣지 않고 따로 센다. 5xx와 타임아웃만 실패다.
http.setResponseCallback(http.expectedStatuses({ min: 200, max: 499 }));

const order4xx = new Rate('order_4xx');
const takerFilled = new Rate('taker_filled');

function range(from, to) {
  return Array.from({ length: to - from + 1 }, (_, i) => from + i);
}

function pick(list) {
  return list[Math.floor(Math.random() * list.length)];
}

function login(ids) {
  const tokens = {};
  for (let i = 0; i < ids.length; i += 50) {
    const chunk = ids.slice(i, i + 50);
    const responses = http.batch(chunk.map((id) => ['POST', `${BASE_URL}/auth/login`,
      JSON.stringify({ email: `load${id}@test.com`, password: PASSWORD }),
      { headers: { 'Content-Type': 'application/json' }, tags: { path: 'setup' } }]));
    responses.forEach((res, j) => {
      if (res.status !== 200) {
        throw new Error(`로그인 실패: load${chunk[j]}@test.com → ${res.status}`);
      }
      tokens[chunk[j]] = res.json('accessToken');
    });
  }
  return tokens;
}

function request(token, stockCode, side, price, tags) {
  return ['POST', `${BASE_URL}/orders`,
    JSON.stringify({ stockCode, orderSide: side, price, quantity: 1 }),
    { headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` }, tags }];
}

function makerPrice(side) {
  const offset = TICK * (1 + Math.floor(Math.random() * MAKER_MAX_LEVEL));
  return side === 'BUY' ? BASE_PRICE - offset : BASE_PRICE + offset;
}

function takerPrice(side) {
  return side === 'BUY' ? BASE_PRICE + TICK * TAKER_CROSS : BASE_PRICE - TICK * TAKER_CROSS;
}

function send(params, tags) {
  const res = http.request(...params);
  order4xx.add(res.status >= 400 && res.status < 500, tags);
  check(res, { '주문 201': (r) => r.status === 201 }, tags);
  return res;
}

// 로그인하고, 종목마다 매수·매도 메이커 주문을 미리 깔아 둔다
// 한 번에 보내는 50건은 계좌 401~450을 하나씩 써서, 같은 계좌로 동시에 주문하지 않는다
export function prepare(prefillPerSide) {
  const tokens = login([...VU_IDS, ...PREFILL_IDS]);
  const requests = [];
  for (const stock of STOCKS) {
    for (let i = 0; i < prefillPerSide; i++) {
      for (const side of ['BUY', 'SELL']) {
        const account = PREFILL_IDS[requests.length % PREFILL_IDS.length];
        requests.push(request(tokens[account], stock, side, makerPrice(side), { path: 'prefill' }));
      }
    }
  }
  for (let i = 0; i < requests.length; i += PREFILL_IDS.length) {
    http.batch(requests.slice(i, i + PREFILL_IDS.length)).forEach((res) => {
      if (res.status !== 201) {
        throw new Error(`호가창 채우기 실패: ${res.status} ${res.body}`);
      }
    });
  }
  return tokens;
}

// 이 VU가 전담하는 계좌. VU는 시나리오 하나에만 속하므로 계좌도 메이커나 테이커 한쪽에서만 쓰인다
function myToken(tokens) {
  const id = exec.vu.idInTest;
  if (id > VU_ACCOUNTS) {
    throw new Error(`VU ${id}개째: 계좌(${VU_ACCOUNTS}개)보다 VU가 많다. maxVUs 합계를 ${VU_ACCOUNTS} 이하로 둔다`);
  }
  return tokens[id];
}

export function makerOrder(tokens, tags) {
  const side = Math.random() < 0.5 ? 'BUY' : 'SELL';
  const t = { ...tags, path: 'maker', side };
  send(request(myToken(tokens), pick(STOCKS), side, makerPrice(side), t), t);
}

export function takerOrder(tokens, tags) {
  const side = Math.random() < 0.5 ? 'BUY' : 'SELL';
  const t = { ...tags, path: 'taker', side };
  const res = send(request(myToken(tokens), pick(STOCKS), side, takerPrice(side), t), t);
  if (res.status === 201) {
    // 호가창 깊이가 바닥나면 테이커가 체결되지 못하고 대기 주문(NEW)이 된다
    takerFilled.add(res.json('status') === 'FILLED', tags);
  }
}

export function kst(millis) {
  return new Date(millis + 9 * 3600 * 1000).toISOString().replace('T', ' ').slice(0, 19);
}

export function toMillis(duration) {
  const m = /^(\d+)(ms|s|m)$/.exec(duration);
  if (!m) throw new Error(`시간 형식 오류: ${duration}`);
  return Number(m[1]) * { ms: 1, s: 1000, m: 60000 }[m[2]];
}
