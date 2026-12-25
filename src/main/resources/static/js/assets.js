import {del, download, get, patch, post, put, query} from './api.js';
import {
    badge, confirmDialog, dateTime, details, formDialog, h, LABELS, linkButton, money, openDialog,
    options, pager, searchEmployees, selectBox, table, text, toast,
} from './ui.js';

// 서버의 AssetStatus.canChangeDirectlyTo와 같은 표. 여기서는 버튼을 고르는 데만 쓰고, 최종 판단은 서버가 한다.
const NEXT_STATUS = {
    IN_STOCK: ['REPAIR', 'LOST', 'DISPOSED'],
    REPAIR: ['IN_STOCK', 'LOST', 'DISPOSED'],
    LOST: ['IN_STOCK', 'DISPOSED'],
    IN_USE: [],
    DISPOSED: [],
};
const CATEGORIES = options('DESKTOP', 'LAPTOP', 'MONITOR', 'PERIPHERAL', 'ETC');

const fields = (asset = {}) => [
    {name: 'assetTag', label: '자산번호', required: true, max: 30, value: asset.assetTag},
    {name: 'category', label: '분류', type: 'select', required: true, options: CATEGORIES, value: asset.category},
    {name: 'modelName', label: '모델명', required: true, max: 100, value: asset.modelName},
    {name: 'manufacturer', label: '제조사', max: 50, value: asset.manufacturer},
    {name: 'serialNo', label: '시리얼번호', max: 100, value: asset.serialNo},
    {name: 'purchaseDate', label: '구매일', type: 'date', value: asset.purchaseDate},
    {name: 'purchasePrice', label: '구매가(원)', type: 'number', value: asset.purchasePrice},
    {name: 'warrantyEndDate', label: '보증 만료일', type: 'date', value: asset.warrantyEndDate},
    {name: 'location', label: '위치', max: 100, value: asset.location},
    {name: 'memo', label: '메모', type: 'textarea', max: 500, value: asset.memo},
];

export function assetsView() {
    const filter = {status: '', category: '', keyword: ''};
    const list = h('div');
    let page = 0;

    async function load(move = 0) {
        page = move;
        const result = await get('/assets' + query({...filter, page}));
        list.replaceChildren(table([
            ['자산번호', a => linkButton(a.assetTag, () => openAsset(a.id, () => load(page)))],
            ['분류', a => LABELS[a.category]],
            ['모델명', a => a.modelName, 'wrap'],
            ['제조사', a => text(a.manufacturer)],
            ['시리얼번호', a => text(a.serialNo)],
            ['위치', a => text(a.location)],
            ['상태', a => badge(a.status)],
        ], result.content, '조건에 맞는 자산이 없습니다.'), pager(result, move => run(() => load(move))));
    }

    const search = e => { e?.preventDefault(); return run(() => load()); };
    const toolbar = h('form', {class: 'toolbar', role: 'search', onsubmit: search},
        selectBox('status', options('IN_STOCK', 'IN_USE', 'REPAIR', 'LOST', 'DISPOSED'),
            {empty: '전체 상태', label: '상태', onchange: e => { filter.status = e.target.value; search(); }}),
        selectBox('category', CATEGORIES,
            {empty: '전체 분류', label: '분류', onchange: e => { filter.category = e.target.value; search(); }}),
        h('input', {type: 'search', placeholder: '자산번호·모델명·시리얼', 'aria-label': '검색어', oninput: e => filter.keyword = e.target.value}),
        h('button', {}, '검색'));

    const actions = h('div', {class: 'actions'},
        h('button', {type: 'button', onclick: () => run(() => download('/assets/export' + query(filter)))}, '엑셀 내보내기'),
        h('button', {type: 'button', onclick: () => openImport(() => load())}, '엑셀 업로드'),
        h('button', {
            type: 'button', class: 'primary', onclick: () => formDialog('자산 등록', fields(), async values => {
                await post('/assets', values);
                toast('자산을 등록했습니다.');
                await load();
            }),
        }, '자산 등록'));

    search();
    return [h('div', {class: 'title'}, h('h1', {}, '자산'), actions), toolbar, list];
}

function openAsset(id, onChanged) {
    openDialog('자산 상세', async ({refresh, close}) => {
        const [asset, history] = await Promise.all([get(`/assets/${id}`), get(`/assets/${id}/assignments` + query({size: 100}))]);
        const user = asset.currentUser;
        const done = async message => { toast(message); await Promise.all([refresh(), onChanged()]); };

        const assign = () => formDialog('자산 지급', [
            {name: 'employeeId', label: '받을 직원', type: 'search', required: true, search: searchEmployees},
            {name: 'note', label: '메모', max: 200},
        ], async values => { await post(`/assets/${id}/assignments`, values); await done('지급했습니다.'); }, {submitLabel: '지급'});

        const giveBack = () => formDialog('자산 회수', [{name: 'note', label: '회수 메모', max: 200}], async values => {
            await patch(`/assignments/${user.assignmentId}/return`, values);
            await done('회수했습니다.');
        }, {message: `${user.name}님에게서 ${asset.assetTag}을(를) 회수합니다.`, submitLabel: '회수'});

        const changeStatus = status => confirmDialog(`${LABELS[status]} 처리`,
            status === 'DISPOSED' ? '폐기하면 다시 되돌릴 수 없습니다.' : `상태를 '${LABELS[status]}'(으)로 바꿉니다.`,
            async () => { await patch(`/assets/${id}/status`, {status}); await done('상태를 바꿨습니다.'); },
            {danger: status === 'DISPOSED'});

        const remove = () => confirmDialog('자산 삭제', '잘못 등록한 자산만 삭제하세요. 지급·라이선스 이력이 있으면 삭제할 수 없습니다.', async () => {
            await del(`/assets/${id}`);
            toast('삭제했습니다.');
            close();
            await onChanged();
        }, {danger: true});

        return [
            details(
                ['자산번호', asset.assetTag], ['상태', badge(asset.status)],
                ['현재 사용자', user ? `${user.name} (${user.empNo}, ${user.departmentName})` : '-'],
                ['분류', LABELS[asset.category]], ['모델명', asset.modelName], ['제조사', text(asset.manufacturer)],
                ['시리얼번호', text(asset.serialNo)], ['구매일', text(asset.purchaseDate)], ['구매가', money(asset.purchasePrice)],
                ['보증 만료일', text(asset.warrantyEndDate)], ['위치', text(asset.location)], ['메모', text(asset.memo)]),
            h('div', {class: 'actions'},
                asset.status === 'IN_STOCK' && h('button', {type: 'button', class: 'primary', onclick: assign}, '지급'),
                user && h('button', {type: 'button', class: 'primary', onclick: giveBack}, '회수'),
                h('button', {
                    type: 'button', onclick: () => formDialog('자산 수정', fields(asset), async values => {
                        await put(`/assets/${id}`, values);
                        await done('수정했습니다.');
                    }),
                }, '수정'),
                NEXT_STATUS[asset.status].map(s => h('button', {type: 'button', onclick: () => changeStatus(s)}, `${LABELS[s]} 처리`)),
                asset.status === 'IN_STOCK' && h('button', {type: 'button', class: 'danger', onclick: remove}, '삭제')),
            h('h3', {}, '사용 이력'),
            table([
                ['사용자', a => `${a.employeeName} (${a.empNo})`],
                ['지급', a => dateTime(a.assignedAt)],
                ['회수', a => a.returnedAt ? dateTime(a.returnedAt) : badge('IN_USE')],
                ['메모', a => text(a.note), 'wrap'],
                ['처리자', a => text(a.assignedBy)],
            ], history.content, '지급한 적이 없습니다.'),
        ];
    });
}

function openImport(onChanged) {
    formDialog('엑셀 업로드', [
        {name: 'file', label: '파일(.xlsx)', type: 'file', required: true, help: '자산번호가 이미 있으면 수정, 없으면 등록합니다. 빈 칸은 기존 값을 지웁니다.'},
        {name: 'mode', label: '방식', type: 'select', required: true, value: 'check', options: [['check', '검사만 하기(저장 안 함)'], ['save', '저장하기']]},
    ], async ({file, mode}) => {
        if (!file) throw new Error('파일을 고르세요.');
        const form = new FormData();
        form.append('file', file);
        const result = await post('/assets/import' + query({dryRun: mode !== 'save'}), form);
        const summary = `전체 ${result.totalRows}행: 등록 ${result.created}, 수정 ${result.updated}`;
        if (result.dryRun) {
            return `검사 통과 (저장하지 않음)\n${summary}\n저장하려면 방식을 '저장하기'로 바꾸세요.`;
        }
        toast(`저장했습니다. ${summary}`);
        await onChanged();
    }, {
        submitLabel: '실행',
        message: h('span', {}, '양식이 없으면 먼저 받으세요. ', linkButton('양식 받기', () => run(() => download('/assets/import/template')))),
    });
}

export async function run(action) {
    try {
        await action();
    } catch (e) {
        if (e.code !== 'LOGIN_REQUIRED') toast(e.message);   // 이때는 로그인 화면이 대신 안내한다
    }
}
