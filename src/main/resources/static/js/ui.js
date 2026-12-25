// 화면 부품. 사용자가 입력한 값은 항상 텍스트로만 넣는다(innerHTML을 쓰지 않아 스크립트가 실행될 수 없다).
import {get, query} from './api.js';

export function h(tag, props = {}, ...children) {
    const el = document.createElement(tag);
    for (const [key, value] of Object.entries(props)) {
        if (value == null || value === false) continue;
        if (key.startsWith('on')) el.addEventListener(key.slice(2), value);
        else if (key === 'class') el.className = value;
        else if (key === 'value') el.value = value;
        else el.setAttribute(key, value === true ? '' : value);
    }
    el.append(...children.flat().filter(c => c != null && c !== false));
    return el;
}

export const LABELS = {
    IN_STOCK: '재고', IN_USE: '사용 중', REPAIR: '수리', DISPOSED: '폐기', LOST: '분실',
    DESKTOP: '데스크톱', LAPTOP: '노트북', MONITOR: '모니터', PERIPHERAL: '주변기기', ETC: '기타',
    ACTIVE: '재직', RESIGNED: '퇴사', PER_USER: '사용자 단위', PER_DEVICE: '장비 단위',
    ADMIN: '관리자', USER: '일반 사용자',
};
const TONES = {IN_STOCK: 'good', IN_USE: 'info', REPAIR: 'warn', DISPOSED: '', LOST: 'bad', ACTIVE: 'good', RESIGNED: ''};

export const options = (...keys) => keys.map(key => [key, LABELS[key]]);
export const badge = key => h('span', {class: `badge ${TONES[key] ?? ''}`}, LABELS[key] ?? key);
export const dateTime = value => value ? value.slice(0, 16).replace('T', ' ') : '-';
export const money = value => value == null ? '-' : Number(value).toLocaleString('ko-KR') + '원';
export const text = value => value == null || value === '' ? '-' : String(value);
export const linkButton = (label, onclick) => h('button', {class: 'link', type: 'button', onclick}, label);

let toastTimer;
export function toast(message) {
    const el = document.getElementById('toast');
    el.textContent = message;
    el.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.remove('show'), 3000);
}

// columns: [제목, 행 => 셀 내용, (선택) 'wrap']
export function table(columns, rows, emptyMessage) {
    if (!rows.length) return h('div', {class: 'table empty'}, emptyMessage);
    return h('div', {class: 'table'}, h('table', {},
        h('thead', {}, h('tr', {}, columns.map(([title]) => h('th', {scope: 'col'}, title)))),
        h('tbody', {}, rows.map(row => h('tr', {}, columns.map(([, cell, cls]) => h('td', {class: cls}, cell(row))))))));
}

export function pager(page, onMove) {
    return h('div', {class: 'pager'},
        h('button', {type: 'button', disabled: page.page === 0, onclick: () => onMove(page.page - 1)}, '이전'),
        `${page.page + 1} / ${Math.max(page.totalPages, 1)} 페이지 · 전체 ${page.totalElements}건`,
        h('button', {type: 'button', disabled: page.page + 1 >= page.totalPages, onclick: () => onMove(page.page + 1)}, '다음'));
}

export function details(...pairs) {
    return h('dl', {}, pairs.flatMap(([title, value]) => [h('dt', {}, title), h('dd', {}, value)]));
}

export function selectBox(name, entries, {empty, value = '', label, onchange} = {}) {
    const select = h('select', {name, 'aria-label': label, onchange},
        empty != null && h('option', {value: ''}, empty),
        entries.map(([key, title]) => h('option', {value: key}, title)));
    select.value = value ?? '';
    return select;
}

// 열려 있는 동안 render를 다시 불러 내용을 새로 그릴 수 있는 창
export async function openDialog(title, render) {
    const body = h('div');
    const dialog = h('dialog', {'aria-label': title},
        h('div', {class: 'title'}, h('h2', {}, title), h('button', {type: 'button', onclick: () => dialog.close()}, '닫기')), body);
    dialog.addEventListener('close', () => dialog.remove());
    const refresh = async () => body.replaceChildren(...[await render({refresh, close: () => dialog.close()})].flat().filter(Boolean));
    try {
        await refresh();
    } catch (e) {
        toast(e.message);
        return;
    }
    document.body.append(dialog);
    dialog.showModal();
}

export function confirmDialog(title, message, action, {confirmLabel = title, danger = false} = {}) {
    return formDialog(title, [], action, {message, submitLabel: confirmLabel, danger});
}

// fields: {name, label, type, required, options, value, help, max}
// 서버가 준 칸별 오류(errors)는 해당 칸 아래에, 나머지는 위쪽에 보여 준다.
export function formDialog(title, fields, onSubmit, {message, submitLabel = '저장', danger = false} = {}) {
    const formError = h('p', {class: 'error', role: 'alert'});
    const fieldErrors = {};
    const submit = h('button', {class: danger ? 'danger' : 'primary'}, submitLabel);

    const form = h('form', {class: 'fields', novalidate: true},
        message && h('p', {}, message),
        fields.map(field => {
            fieldErrors[field.name] = h('small', {class: 'error'});
            return h('label', {class: 'field'},
                h('span', {}, field.label + (field.required ? ' *' : '')),
                createInput(field),
                field.help && h('small', {}, field.help),
                fieldErrors[field.name]);
        }),
        formError,
        h('div', {class: 'actions'}, submit, h('button', {type: 'button', onclick: () => dialog.close()}, '취소')));

    const dialog = h('dialog', {class: 'small', 'aria-label': title}, h('h2', {}, title), form);
    dialog.addEventListener('close', () => dialog.remove());

    form.addEventListener('submit', async event => {
        event.preventDefault();
        formError.textContent = '';
        Object.values(fieldErrors).forEach(el => el.textContent = '');
        submit.disabled = true;   // 두 번 눌러 중복 요청이 가지 않게 한다
        try {
            const notice = await onSubmit(readForm(form, fields));   // 글자를 돌려주면 창을 닫지 않고 보여 준다
            formError.classList.toggle('info', Boolean(notice));
            if (notice) formError.textContent = notice;
            else dialog.close();
        } catch (e) {
            formError.classList.remove('info');
            const others = [];
            for (const {field, reason} of e.errors ?? []) {
                if (fieldErrors[field]) fieldErrors[field].textContent = reason;
                else others.push(`${field}: ${reason}`);
            }
            formError.textContent = [e.message, ...others].join('\n');
        } finally {
            submit.disabled = false;
        }
    });
    document.body.append(dialog);
    dialog.showModal();
}

function createInput({name, type = 'text', options: entries, value, max, search}) {
    if (type === 'select') return selectBox(name, entries, {empty: '선택하세요', value});
    if (type === 'textarea') return h('textarea', {name, rows: 3, maxlength: max, value: value ?? ''});
    if (type === 'search') return searchPicker(name, search);
    if (type === 'file') return h('input', {name, type, accept: '.xlsx'});
    return h('input', {name, type, maxlength: max, value: value ?? '', autocomplete: type === 'password' ? 'new-password' : 'off'});
}

// 이름을 입력하면 목록에서 고르는 칸. search는 검색어를 받아 [[id, 표시 이름], ...]을 돌려준다.
function searchPicker(name, search) {
    const select = h('select', {name, size: 5});
    let timer;
    let latest = 0;
    const load = async keyword => {
        const turn = ++latest;
        const entries = await search(keyword).catch(() => []);
        if (turn !== latest) return;   // 늦게 도착한 이전 검색 결과는 버린다
        select.replaceChildren(...entries.map(([id, title]) => h('option', {value: id}, title)));
        if (!entries.length) select.append(h('option', {disabled: true}, '결과 없음'));
    };
    load('');
    return h('div', {class: 'field'},
        h('input', {
            type: 'search', placeholder: '검색', 'aria-label': '검색',
            oninput: e => { clearTimeout(timer); timer = setTimeout(() => load(e.target.value), 250); },
        }), select);
}

// 빈 칸은 null로 보낸다.
function readForm(form, fields) {
    return Object.fromEntries(fields.map(({name, type}) => {
        const element = form.elements[name];
        if (type === 'file') return [name, element.files[0] ?? null];
        const value = type === 'password' ? element.value : element.value.trim();
        if (value === '') return [name, null];
        return [name, type === 'number' || type === 'search' ? Number(value) : value];
    }));
}

export const searchEmployees = async keyword =>
    (await get('/employees' + query({status: 'ACTIVE', keyword, size: 20, sort: 'name'}))).content
        .map(e => [e.id, `${e.name} (${e.empNo}, ${e.departmentName})`]);

export const searchAssets = async keyword =>
    (await get('/assets' + query({keyword, size: 20, sort: 'assetTag'}))).content
        .filter(a => a.status !== 'DISPOSED' && a.status !== 'LOST')
        .map(a => [a.id, `${a.assetTag} (${a.modelName}, ${LABELS[a.status]})`]);
