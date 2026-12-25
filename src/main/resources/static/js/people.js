import {del, get, patch, post, put, query} from './api.js';
import {run} from './assets.js';
import {
    badge, confirmDialog, dateTime, details, formDialog, h, linkButton, openDialog, options, pager, selectBox, table, toast,
} from './ui.js';

const allDepartments = async () => (await get('/departments' + query({size: 200, sort: 'name'}))).content;
const departmentOptions = departments => departments.map(d => [d.id, d.name]);

const employeeFields = (departments, employee = {}) => [
    {name: 'empNo', label: '사번', required: true, max: 20, value: employee.empNo},
    {name: 'name', label: '이름', required: true, max: 50, value: employee.name},
    {name: 'email', label: '이메일', type: 'email', required: true, max: 100, value: employee.email},
    {name: 'departmentId', label: '부서', type: 'select', required: true, options: departmentOptions(departments), value: employee.departmentId},
];

export async function employeesView() {
    const departments = await allDepartments();
    const filter = {departmentId: '', status: 'ACTIVE', keyword: ''};
    const list = h('div');
    let page = 0;

    async function load(move = 0) {
        page = move;
        const result = await get('/employees' + query({...filter, page}));
        list.replaceChildren(table([
            ['이름', e => linkButton(e.name, () => openEmployee(e.id, departments, () => load(page)))],
            ['사번', e => e.empNo],
            ['부서', e => e.departmentName],
            ['이메일', e => e.email],
            ['상태', e => badge(e.status)],
        ], result.content, '조건에 맞는 직원이 없습니다.'), pager(result, move => run(() => load(move))));
    }

    const search = e => { e?.preventDefault(); return run(() => load()); };
    const toolbar = h('form', {class: 'toolbar', role: 'search', onsubmit: search},
        selectBox('departmentId', departmentOptions(departments),
            {empty: '전체 부서', label: '부서', onchange: e => { filter.departmentId = e.target.value; search(); }}),
        selectBox('status', options('ACTIVE', 'RESIGNED'),
            {empty: '전체 상태', label: '상태', value: 'ACTIVE', onchange: e => { filter.status = e.target.value; search(); }}),
        h('input', {type: 'search', placeholder: '이름·사번·이메일', 'aria-label': '검색어', oninput: e => filter.keyword = e.target.value}),
        h('button', {}, '검색'));
    const create = h('button', {
        type: 'button', class: 'primary', onclick: () => departments.length
            ? formDialog('직원 등록', employeeFields(departments), async values => {
                await post('/employees', values);
                toast('직원을 등록했습니다.');
                await load();
            })
            : toast('부서를 먼저 등록하세요.'),
    }, '직원 등록');

    search();
    return [h('div', {class: 'title'}, h('h1', {}, '직원'), create), toolbar, list];
}

function openEmployee(id, departments, onChanged) {
    openDialog('직원 상세', async ({refresh}) => {
        const [employee, history] = await Promise.all([get(`/employees/${id}`), get(`/employees/${id}/assignments` + query({size: 100}))]);
        const active = employee.status === 'ACTIVE';
        const done = async message => { toast(message); await Promise.all([refresh(), onChanged()]); };

        return [
            details(['이름', employee.name], ['상태', badge(employee.status)], ['사번', employee.empNo],
                ['부서', employee.departmentName], ['이메일', employee.email]),
            active && h('div', {class: 'actions'},
                h('button', {
                    type: 'button', onclick: () => formDialog('직원 수정', employeeFields(departments, employee), async values => {
                        await put(`/employees/${id}`, values);
                        await done('수정했습니다.');
                    }),
                }, '수정'),
                h('button', {
                    type: 'button', onclick: () => formDialog('로그인 계정 만들기', [
                        {name: 'loginId', label: '아이디', required: true, max: 50, help: '영문·숫자·._- 4~50자'},
                        {name: 'password', label: '비밀번호', type: 'password', required: true, max: 64, help: '영문·숫자·기호 8~64자'},
                        {name: 'role', label: '권한', type: 'select', required: true, options: options('USER', 'ADMIN'), value: 'USER'},
                    ], async values => {
                        await post('/user-accounts', {...values, employeeId: id});
                        toast('계정을 만들었습니다.');
                    }),
                }, '계정 만들기'),
                h('button', {
                    type: 'button', class: 'danger', onclick: () => confirmDialog('퇴사 처리',
                        `${employee.name}님을 퇴사 처리하고 로그인 계정을 잠급니다. 사용 중인 자산과 라이선스를 먼저 회수해야 합니다.`,
                        async () => { await patch(`/employees/${id}/resign`); await done('퇴사 처리했습니다.'); }, {danger: true}),
                }, '퇴사 처리')),
            h('h3', {}, '자산 사용 이력'),
            table([
                ['자산번호', a => a.assetTag],
                ['모델명', a => a.modelName, 'wrap'],
                ['지급', a => dateTime(a.assignedAt)],
                ['회수', a => a.returnedAt ? dateTime(a.returnedAt) : badge('IN_USE')],
            ], history.content, '지급받은 자산이 없습니다.'),
        ];
    });
}

export function departmentsView() {
    const list = h('div');
    const fields = (d = {}) => [
        {name: 'code', label: '부서 코드', required: true, max: 20, value: d.code},
        {name: 'name', label: '부서명', required: true, max: 50, value: d.name},
    ];
    let page = 0;

    async function load(move = 0) {
        page = move;
        const result = await get('/departments' + query({page}));
        list.replaceChildren(table([
            ['코드', d => d.code],
            ['부서명', d => d.name],
            ['', d => h('div', {class: 'actions'},
                h('button', {
                    type: 'button', onclick: () => formDialog('부서 수정', fields(d), async values => {
                        await put(`/departments/${d.id}`, values);
                        toast('수정했습니다.');
                        await load(page);
                    }),
                }, '수정'),
                h('button', {
                    type: 'button', class: 'danger', onclick: () => confirmDialog('부서 삭제', `${d.name} 부서를 삭제합니다.`, async () => {
                        await del(`/departments/${d.id}`);
                        toast('삭제했습니다.');
                        await load();
                    }, {danger: true}),
                }, '삭제'))],
        ], result.content, '등록된 부서가 없습니다.'), pager(result, move => run(() => load(move))));
    }

    run(() => load());
    return [h('div', {class: 'title'}, h('h1', {}, '부서'),
        h('button', {
            type: 'button', class: 'primary', onclick: () => formDialog('부서 등록', fields(), async values => {
                await post('/departments', values);
                toast('부서를 등록했습니다.');
                await load();
            }),
        }, '부서 등록')), h('div', {class: 'toolbar'}), list];
}
