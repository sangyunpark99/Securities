// 기준선 용량 측정
// STEPS는 메이커 + 테이커 합산 초당 주문 수. 메이커와 테이커가 절반씩 나눠 같은 속도로 보낸다
// 예열 뒤 단계마다 RAMP 동안 올리고 HOLD 동안 유지한다. 요청에 step 태그를 붙여 단계별로 본다
import { prepare, makerOrder, takerOrder, kst, toMillis } from '../lib/orders.js';

const STEPS = (__ENV.STEPS || '10,20,40,80').split(',').map(Number);
const WARMUP = __ENV.WARMUP || '2m';
const RAMP = __ENV.RAMP || '30s';
const HOLD = __ENV.HOLD || '3m';
const P99 = Number(__ENV.P99 || 500);

function timeline() {
  const windows = [{ step: 'warmup', from: 0, to: toMillis(WARMUP) }];
  let t = toMillis(WARMUP);
  for (const rate of STEPS) {
    windows.push({ step: 'ramp', from: t, to: t + toMillis(RAMP) });
    t += toMillis(RAMP);
    windows.push({ step: String(rate), from: t, to: t + toMillis(HOLD) });
    t += toMillis(HOLD);
  }
  return windows;
}

const WINDOWS = timeline();

function stages() {
  const result = [{ target: STEPS[0] / 2, duration: WARMUP }];
  for (const rate of STEPS) {
    result.push({ target: rate / 2, duration: RAMP });
    result.push({ target: rate / 2, duration: HOLD });
  }
  return result;
}

function thresholds() {
  const result = {};
  for (const rate of STEPS) {
    result[`http_req_duration{path:maker,step:${rate}}`] = [`p(99)<${P99}`];
    result[`http_req_duration{path:taker,step:${rate}}`] = [`p(99)<${P99}`];
    result[`http_req_failed{step:${rate}}`] = ['rate<0.005'];
    result[`order_4xx{step:${rate}}`] = ['rate<0.001'];
    result[`taker_filled{step:${rate}}`] = ['rate>0.9'];
  }
  return result;
}

function scenario(exec) {
  return {
    executor: 'ramping-arrival-rate', exec, startRate: STEPS[0] / 2, timeUnit: '1s',
    // 메이커와 테이커의 maxVUs 합계가 VU 계좌 수(400)를 넘지 않게 한다
    preAllocatedVUs: 50, maxVUs: Number(__ENV.MAX_VUS || 200), stages: stages(),
  };
}

export const options = {
  setupTimeout: '3m',
  scenarios: { maker: scenario('maker'), taker: scenario('taker') },
  thresholds: { checks: ['rate>0.99'], ...thresholds() },
  summaryTrendStats: ['avg', 'p(50)', 'p(95)', 'p(99)', 'max'],
};

function stepAt(startedAt) {
  const elapsed = Date.now() - startedAt;
  const w = WINDOWS.find((x) => elapsed >= x.from && elapsed < x.to);
  return w ? w.step : 'end';
}

export function setup() {
  const tokens = prepare(Number(__ENV.PREFILL || 50));
  const startedAt = Date.now();
  console.log(`[capacity] 시작 ${kst(startedAt)} KST, 단계 ${STEPS.join(' → ')}건/s, 단계마다 ${RAMP} 증가 + ${HOLD} 유지, P99 기준 ${P99}ms`);
  return { tokens, startedAt };
}

export function maker({ tokens, startedAt }) {
  makerOrder(tokens, { step: stepAt(startedAt) });
}

export function taker({ tokens, startedAt }) {
  takerOrder(tokens, { step: stepAt(startedAt) });
}

export function teardown({ startedAt }) {
  for (const w of WINDOWS) {
    if (w.step === 'ramp') continue;
    console.log(`[capacity] ${kst(startedAt + w.from)} ~ ${kst(startedAt + w.to)} KST: ${w.step === 'warmup' ? '예열' : `초당 ${w.step}건`}`);
  }
  console.log(`[capacity] 종료 ${kst(Date.now())} KST`);
}
