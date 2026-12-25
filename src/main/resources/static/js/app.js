// 시작점. 로그인 여부와 권한에 따라 메뉴를 고르고, 주소의 # 뒤 이름으로 화면을 바꾼다.
import {get, post} from './api.js';
import {assetsView} from './assets.js';
import {licensesView} from './licenses.js';
import {departmentsView, employeesView} from './people.js';
import {dateTime, h, LABELS, table, text, toast} from './ui.js';

const header = document.getElementById('header');
const main = document.getElementById('main');

// 메뉴를 숨기는 것은 편의일 뿐이다. 일반 사용자가 관리자 API를 불러도 서버가 403으로 막는다.
const MENUS = {
    ADMIN: {assets: ['자산', assetsView], employees: ['직원', employeesView], departments: ['부서', departmentsView],
        licenses: ['라이선스', licensesView], my: ['내 정보', myView]},
    USER: {my: ['내 정보', myView]},
};
let user = null;
let turn = 0;

async function showPage() {
    const menus = MENUS[user.role];
    const name = location.hash.slice(1);
    const current = menus[name] ? name : Object.keys(menus)[0];
    header.replaceChildren(h('div', {class: 'bar'},
        h('h1', {}, 'PC 자산관리'),
        h('nav', {'aria-label': '메뉴'}, Object.entries(menus).map(([key, [title]]) =>
            h('a', {href: '#' + key, 'aria-current': key === current ? 'page' : null}, title))),
        h('span', {}, `${user.loginId} (${LABELS[user.role]})`),
        h('button', {type: 'button', onclick: logout}, '로그아웃')));
    const mine = ++turn;
    try {
        const content = await menus[current][1]();
        if (mine === turn && user) main.replaceChildren(...content);   // 그 사이 다른 메뉴를 눌렀으면 버린다
    } catch (e) {
        if (e.code !== 'LOGIN_REQUIRED') toast(e.message);
    }
}

function showLogin(message = '') {
    user = null;
    turn++;
    document.querySelectorAll('dialog').forEach(d => d.close());
    header.replaceChildren();
    const error = h('p', {class: 'error', role: 'alert'}, message);
    const button = h('button', {class: 'primary'}, '로그인');
    const form = h('form', {
        class: 'fields', onsubmit: async event => {
            event.preventDefault();
            button.disabled = true;
            error.textContent = '';
            try {
                user = await post('/auth/login', {loginId: form.elements.loginId.value.trim(), password: form.elements.password.value});
                await showPage();
            } catch (e) {
                error.textContent = e.errors?.[0]?.reason ?? e.message;
            } finally {
                button.disabled = false;
            }
        },
    },
    h('label', {class: 'field'}, h('span', {}, '아이디'), h('input', {name: 'loginId', autocomplete: 'username'})),
    h('label', {class: 'field'}, h('span', {}, '비밀번호'), h('input', {name: 'password', type: 'password', autocomplete: 'current-password'})),
    error, button);
    main.replaceChildren(h('section', {class: 'login'}, h('h1', {}, 'PC 자산관리'), form));
    form.elements.loginId.focus();
}

async function logout() {
    try {
        await post('/auth/logout');
    } catch (e) {
        toast(e.message);
        return;
    }
    await start();
}

async function myView() {
    const [assets, licenses] = await Promise.all([get('/me/assets?size=100'), get('/me/licenses?size=100')]);
    return [
        h('h1', {}, '내 정보'),
        h('h3', {}, '사용 중인 자산'),
        table([
            ['자산번호', a => a.assetTag], ['분류', a => LABELS[a.category]], ['모델명', a => a.modelName, 'wrap'],
            ['시리얼번호', a => text(a.serialNo)], ['지급일', a => dateTime(a.assignedAt)],
        ], assets.content, '지급받은 자산이 없습니다.'),
        h('h3', {}, '사용 중인 라이선스'),
        table([
            ['이름', l => l.name], ['공급사', l => text(l.vendor)],
            ['만료일', l => l.expiresAt ?? '영구'], ['배정일', l => dateTime(l.allocatedAt)],
        ], licenses.content, '배정받은 라이선스가 없습니다.'),
    ];
}

// 로그인 상태를 확인한다. 이 요청으로 CSRF 토큰 쿠키도 받는다.
async function start() {
    try {
        user = await get('/auth/me');
        await showPage();
    } catch (e) {
        showLogin(e.code === 'LOGIN_REQUIRED' ? '' : e.message);
    }
}

window.addEventListener('hashchange', () => user && showPage());
window.addEventListener('login-required', () => user && showLogin('로그인 시간이 지났습니다. 다시 로그인하세요.'));
start();
