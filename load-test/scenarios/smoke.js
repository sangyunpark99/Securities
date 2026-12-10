// 도구 확인용: 초당 5건(메이커 2.5 + 테이커 2.5)으로 2분
// 체결률 50% 근처, 4xx 0, 5xx 0, 불변식 통과를 확인한다
import { prepare, makerOrder, takerOrder } from '../lib/orders.js';

const DURATION = __ENV.DURATION || '2m';

export const options = {
  setupTimeout: '3m',
  scenarios: {
    maker: { executor: 'constant-arrival-rate', exec: 'maker', rate: 5, timeUnit: '2s',
             duration: DURATION, preAllocatedVUs: 10, maxVUs: 50 },
    taker: { executor: 'constant-arrival-rate', exec: 'taker', rate: 5, timeUnit: '2s',
             duration: DURATION, preAllocatedVUs: 10, maxVUs: 50 },
  },
  thresholds: {
    // 주문 201 비율. 다른 기준은 데이터가 0건이면 통과로 표시되므로, 요약에서 건수(out of N)도 함께 본다
    checks: ['rate>0.99'],
    http_req_failed: ['rate<0.005'],
    order_4xx: ['rate<0.001'],
    taker_filled: ['rate>0.9'],
  },
  summaryTrendStats: ['avg', 'p(50)', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  return { tokens: prepare(Number(__ENV.PREFILL || 20)) };
}

export function maker({ tokens }) {
  makerOrder(tokens, { step: 'smoke' });
}

export function taker({ tokens }) {
  takerOrder(tokens, { step: 'smoke' });
}
