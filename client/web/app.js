const DEPTH = 10;
const RECONNECT_DELAY_MS = 1000;

const books = new Map();
let token = sessionStorage.getItem('token');
let streams = [];

const $ = (id) => document.getElementById(id);
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
const fmt = (value) => Number(value).toLocaleString('ko-KR');
const sideLabel = (side) => (side === 'BUY' ? '매수' : '매도');

function escapeHtml(value) {
    return String(value).replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
}

async function api(path, options = {}) {
    if (!token && !path.startsWith('/auth/')) {
        throw new Error('먼저 로그인하세요');
    }
    const headers = { 'Content-Type': 'application/json' };
    if (token) {
        headers.Authorization = `Bearer ${token}`;
    }
    const response = await fetch(`/api${path}`, { ...options, headers });
    const body = await response.json().catch(() => null);
    if (response.status === 401 && token) {
        logout('로그인이 만료됐습니다. 다시 로그인하세요');
    }
    if (!response.ok) {
        throw new Error(body?.detail ?? `요청 실패 (${response.status})`);
    }
    return body;
}

function openStream(path, { onConnected, onEvent, onStatus }) {
    const controller = new AbortController();
    (async () => {
        while (!controller.signal.aborted) {
            try {
                const response = await fetch(`/api${path}`, {
                    headers: { Authorization: `Bearer ${token}` },
                    signal: controller.signal,
                });
                if (response.status === 401) {
                    logout('로그인이 만료됐습니다. 다시 로그인하세요');
                    return;
                }
                if (!response.ok) {
                    throw new Error(`응답 코드 ${response.status}`);
                }
                onStatus('연결됨');
                onConnected();
                await readEvents(response.body, onEvent);
            } catch (e) {
                if (controller.signal.aborted) {
                    return;
                }
            }
            onStatus('재연결 중');
            await sleep(RECONNECT_DELAY_MS);
        }
    })();
    return controller;
}

async function readEvents(body, onEvent) {
    const reader = body.pipeThrough(new TextDecoderStream()).getReader();
    let buffer = '';
    try {
        while (true) {
            const { value, done } = await reader.read();
            if (done) {
                return;
            }
            buffer += value;
            let index;
            while ((index = buffer.indexOf('\n\n')) >= 0) {
                const event = parseEvent(buffer.slice(0, index));
                buffer = buffer.slice(index + 2);
                if (event) {
                    onEvent(event.name, event.data);
                }
            }
        }
    } finally {
        reader.cancel().catch(() => {});
    }
}

function parseEvent(raw) {
    let name = null;
    const data = [];
    for (const line of raw.split('\n')) {
        if (line.startsWith('event:')) {
            name = line.slice('event:'.length).trim();
        } else if (line.startsWith('data:')) {
            data.push(line.slice('data:'.length).trim());
        }
    }
    return name ? { name, data: data.join('\n') } : null;
}

function onOrderBookEvent(name, data) {
    if (name === 'reset') {
        books.clear();
    } else if (name === 'snapshot') {
        const snapshot = JSON.parse(data);
        books.set(snapshot.stockCode, {
            seq: snapshot.seq,
            bids: new Map(snapshot.bids.map((level) => [level.price, level.quantity])),
            asks: new Map(snapshot.asks.map((level) => [level.price, level.quantity])),
        });
    } else if (name === 'update') {
        const update = JSON.parse(data);
        const book = books.get(update.stockCode) ?? { seq: 0, bids: new Map(), asks: new Map() };
        if (update.seq !== book.seq + 1) {
            throw new Error(`호가 seq가 건너뛰었습니다: ${update.seq}`);
        }
        for (const level of update.changes) {
            const levels = level.side === 'BUY' ? book.bids : book.asks;
            if (level.quantity === 0) {
                levels.delete(level.price);
            } else {
                levels.set(level.price, level.quantity);
            }
        }
        book.seq = update.seq;
        books.set(update.stockCode, book);
    }
    renderBook();
}

function renderBook() {
    const book = books.get($('stock-code').value.trim());
    const asks = book ? [...book.asks].sort((a, b) => a[0] - b[0]).slice(0, DEPTH).reverse() : [];
    const bids = book ? [...book.bids].sort((a, b) => b[0] - a[0]).slice(0, DEPTH) : [];
    const row = (cls, side, [price, quantity]) =>
        `<tr class="${cls}" data-price="${price}"><td>${side}</td><td>${fmt(price)}</td><td>${fmt(quantity)}</td></tr>`;
    $('asks').innerHTML = asks.map((level) => row('ask', '매도', level)).join('');
    $('bids').innerHTML = bids.map((level) => row('bid', '매수', level)).join('');
}

function onNotificationEvent(name, data) {
    if (name !== 'trade') {
        return;
    }
    const trade = JSON.parse(data);
    const item = document.createElement('li');
    item.textContent = `${new Date().toLocaleTimeString()} ${trade.stockCode} ${sideLabel(trade.side)} `
        + `${fmt(trade.quantity)}주 @ ${fmt(trade.price)}원 체결 (주문 ${trade.orderId})`;
    $('alerts').prepend(item);
    refresh().catch(() => {});
}

async function loadMyOrders() {
    const orders = await api('/orders/me');
    $('my-orders').innerHTML = orders.map((order) => `<tr>
        <td>${order.orderId}</td><td>${escapeHtml(order.stockCode)}</td><td>${sideLabel(order.side)}</td>
        <td>${fmt(order.price)}</td><td>${fmt(order.quantity)}</td><td>${fmt(order.filledQuantity)}</td>
        <td>${fmt(order.remainingQuantity)}</td><td>${order.status}</td></tr>`).join('');
}

async function loadAccount() {
    const account = await api('/accounts/me');
    $('account-number').textContent = account.accountNumber;
    $('balance').textContent = `${fmt(account.balance)}원`;
    $('reserved').textContent = `${fmt(account.reserved)}원`;
    $('available').textContent = `${fmt(account.available)}원`;
    $('holdings').innerHTML = account.holdings.map((holding) => `<tr>
        <td>${escapeHtml(holding.stockCode)}</td><td>${fmt(holding.quantity)}</td>
        <td>${fmt(holding.reservedQuantity)}</td><td>${fmt(holding.availableQuantity)}</td></tr>`).join('');
}

function refresh() {
    return Promise.all([loadMyOrders(), loadAccount()]);
}

function startStreams() {
    streams.forEach((controller) => controller.abort());
    streams = [
        openStream('/orderbook/stream', {
            onConnected: () => books.clear(),
            onEvent: onOrderBookEvent,
            onStatus: (status) => ($('book-status').textContent = status),
        }),
        openStream('/notifications/stream', {
            onConnected: () => refresh().catch(() => {}),
            onEvent: onNotificationEvent,
            onStatus: (status) => ($('notification-status').textContent = status),
        }),
    ];
}

async function run(action, output) {
    try {
        await action();
    } catch (e) {
        output.textContent = e.message;
    }
}

async function login(email, password) {
    const result = await api('/auth/login', {
        method: 'POST',
        body: JSON.stringify({ email, password }),
    });
    token = result.accessToken;
    sessionStorage.setItem('token', token);
    sessionStorage.setItem('email', email);
    startStreams();
    $('auth-status').textContent = `${email} 로그인됨`;
}

function logout(message) {
    token = null;
    sessionStorage.removeItem('token');
    sessionStorage.removeItem('email');
    streams.forEach((controller) => controller.abort());
    streams = [];
    $('auth-status').textContent = message;
}

$('signup').addEventListener('click', () => run(async () => {
    const email = $('signup-email').value;
    const password = $('signup-password').value;
    const result = await api('/auth/signup', {
        method: 'POST',
        body: JSON.stringify({ email, name: $('signup-name').value, password }),
    });
    await login(email, password);
    $('auth-status').textContent += `, 계좌 ${result.accountNumber}`;
}, $('auth-status')));

$('login').addEventListener('click', () => run(
    () => login($('login-email').value, $('login-password').value),
    $('auth-status')));

$('deposit').addEventListener('click', () => run(async () => {
    await api('/accounts/me/deposit', {
        method: 'POST',
        body: JSON.stringify({ amount: Number($('deposit-amount').value) }),
    });
    $('deposit-result').textContent = `${fmt(Number($('deposit-amount').value))}원 입금 완료`;
    await loadAccount();
}, $('deposit-result')));

$('place-order').addEventListener('click', () => run(async () => {
    const result = await api('/orders', {
        method: 'POST',
        body: JSON.stringify({
            stockCode: $('stock-code').value.trim(),
            orderSide: $('side').value,
            price: Number($('price').value),
            quantity: Number($('quantity').value),
        }),
    });
    $('order-result').textContent = `주문 ${result.orderId}: ${result.status}, `
        + `체결 ${fmt(result.filledQuantity)}주, 남은 수량 ${fmt(result.remainingQuantity)}주`;
    await refresh();
}, $('order-result')));

$('stock-code').addEventListener('input', renderBook);

document.querySelector('.book').addEventListener('click', (event) => {
    const row = event.target.closest('tr[data-price]');
    if (row) {
        $('price').value = row.dataset.price;
    }
});

$('logout').addEventListener('click', () => logout('로그아웃됨'));

if (token) {
    $('auth-status').textContent = `${sessionStorage.getItem('email')} 로그인됨`;
    startStreams();
}
