// 서버 API 호출을 모아 둔 파일. 화면 코드는 여기 함수만 쓴다.
const BASE = '/api/v1';

export class ApiError extends Error {
    constructor(status, body) {
        super(body?.message ?? '서버 오류가 발생했습니다. 잠시 후 다시 시도하세요.');
        this.status = status;
        this.code = body?.code;
        this.errors = body?.errors ?? [];
    }
}

function csrfToken() {
    return document.cookie.split('; ').find(c => c.startsWith('XSRF-TOKEN='))?.slice('XSRF-TOKEN='.length) ?? '';
}

async function send(method, path, body) {
    const headers = {};
    if (method !== 'GET') {
        headers['X-XSRF-TOKEN'] = csrfToken();
    }
    if (body !== undefined && !(body instanceof FormData)) {
        headers['Content-Type'] = 'application/json';
        body = JSON.stringify(body);
    }
    let response;
    try {
        response = await fetch(BASE + path, {method, headers, body});
    } catch {
        throw new ApiError(0, {message: '서버에 연결할 수 없습니다.'});
    }
    if (!response.ok) {
        const error = new ApiError(response.status, await response.json().catch(() => null));
        if (error.code === 'LOGIN_REQUIRED') {
            window.dispatchEvent(new Event('login-required'));
        }
        throw error;
    }
    return response;
}

async function json(method, path, body) {
    const response = await send(method, path, body);
    return response.status === 204 ? null : response.json();
}

export const get = path => json('GET', path);
export const post = (path, body) => json('POST', path, body);
export const put = (path, body) => json('PUT', path, body);
export const patch = (path, body) => json('PATCH', path, body);
export const del = path => json('DELETE', path);

// 비어 있는 조건은 빼고 ?a=1&b=2를 만든다.
export function query(params) {
    const entries = Object.entries(params).filter(([, v]) => v !== '' && v != null);
    return entries.length ? '?' + new URLSearchParams(entries) : '';
}

export async function download(path) {
    const response = await send('GET', path);
    const name = /filename="([^"]+)"/.exec(response.headers.get('Content-Disposition') ?? '')?.[1] ?? 'download.xlsx';
    const link = document.createElement('a');
    link.href = URL.createObjectURL(await response.blob());
    link.download = name;
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 10000);
}
