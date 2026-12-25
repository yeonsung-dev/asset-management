import {get, patch, post, put, query} from './api.js';
import {run} from './assets.js';
import {
    confirmDialog, dateTime, details, formDialog, h, LABELS, linkButton, money, openDialog,
    options, pager, searchAssets, searchEmployees, selectBox, table, text, toast,
} from './ui.js';

const fields = (license = {}) => [
    {name: 'name', label: '이름', required: true, max: 100, value: license.name},
    {name: 'vendor', label: '공급사', max: 100, value: license.vendor},
    {name: 'licenseType', label: '유형', type: 'select', required: true, options: options('PER_USER', 'PER_DEVICE'), value: license.licenseType},
    {name: 'totalSeats', label: '좌석 수', type: 'number', required: true, value: license.totalSeats},
    {name: 'purchaseDate', label: '구매일', type: 'date', value: license.purchaseDate},
    {name: 'expiresAt', label: '만료일', type: 'date', value: license.expiresAt, help: '비워 두면 영구 라이선스입니다.'},
    {name: 'cost', label: '비용(원)', type: 'number', value: license.cost},
    {
        name: 'licenseKey', label: '라이선스 키', max: 200,
        help: license.licenseKey ? `현재 ${license.licenseKey}. 비워 두면 그대로 유지합니다.` : '저장 후에는 마지막 4자리만 보입니다.',
    },
];

export function licensesView() {
    const list = h('div');
    let days = '';
    let page = 0;

    async function load(move = 0) {
        page = move;
        const result = await get(days ? '/licenses/expiring' + query({days, page}) : '/licenses' + query({page}));
        list.replaceChildren(table([
            ['이름', l => linkButton(l.name, () => openLicense(l.id, () => load(page)))],
            ['공급사', l => text(l.vendor)],
            ['유형', l => LABELS[l.licenseType]],
            ['사용 / 전체 좌석', l => l.availableSeats === 0
                ? h('span', {class: 'badge warn'}, `${l.usedSeats} / ${l.totalSeats}`) : `${l.usedSeats} / ${l.totalSeats}`],
            ['만료일', l => l.expiresAt ?? '영구'],
            ['비용', l => money(l.cost)],
        ], result.content, days ? '곧 만료되는 라이선스가 없습니다.' : '등록된 라이선스가 없습니다.'),
        pager(result, move => run(() => load(move))));
    }

    run(() => load());
    return [
        h('div', {class: 'title'}, h('h1', {}, '라이선스'), h('button', {
            type: 'button', class: 'primary', onclick: () => formDialog('라이선스 등록', fields(), async values => {
                await post('/licenses', values);
                toast('라이선스를 등록했습니다.');
                await load();
            }),
        }, '라이선스 등록')),
        h('div', {class: 'toolbar'}, selectBox('days', [['30', '30일 안에 만료'], ['90', '90일 안에 만료']],
            {empty: '전체', label: '만료 기간', onchange: e => { days = e.target.value; run(() => load()); }})),
        list,
    ];
}

function openLicense(id, onChanged) {
    openDialog('라이선스 상세', async ({refresh}) => {
        const {license, activeAllocations} = await get(`/licenses/${id}`);
        const perUser = license.licenseType === 'PER_USER';
        const done = async message => { toast(message); await Promise.all([refresh(), onChanged()]); };
        const target = a => perUser ? `${a.employeeName} (${a.empNo})` : a.assetTag;

        const allocate = () => formDialog('좌석 배정', [perUser
            ? {name: 'employeeId', label: '직원', type: 'search', required: true, search: searchEmployees}
            : {name: 'assetId', label: '자산', type: 'search', required: true, search: searchAssets},
        ], async values => {
            if (values.employeeId == null && values.assetId == null) throw new Error('배정할 대상을 고르세요.');
            await post(`/licenses/${id}/allocations`, values);
            await done('배정했습니다.');
        }, {submitLabel: '배정'});

        return [
            details(['이름', license.name], ['공급사', text(license.vendor)], ['유형', LABELS[license.licenseType]],
                ['좌석', `전체 ${license.totalSeats} · 사용 ${license.usedSeats} · 남음 ${license.availableSeats}`],
                ['구매일', text(license.purchaseDate)], ['만료일', license.expiresAt ?? '영구'],
                ['비용', money(license.cost)], ['라이선스 키', text(license.licenseKey)]),
            h('div', {class: 'actions'},
                h('button', {type: 'button', class: 'primary', disabled: license.availableSeats === 0, onclick: allocate}, '좌석 배정'),
                h('button', {
                    type: 'button', onclick: () => formDialog('라이선스 수정', fields(license), async values => {
                        await put(`/licenses/${id}`, values);
                        await done('수정했습니다.');
                    }),
                }, '수정')),
            h('h3', {}, '사용 중인 좌석'),
            table([
                [perUser ? '직원' : '자산', target],
                ['배정', a => dateTime(a.allocatedAt)],
                ['', a => h('button', {
                    type: 'button', onclick: () => confirmDialog('좌석 회수', `${target(a)}의 좌석을 회수합니다.`, async () => {
                        await patch(`/license-allocations/${a.id}/revoke`);
                        await done('회수했습니다.');
                    }),
                }, '회수')],
            ], activeAllocations, '사용 중인 좌석이 없습니다.'),
        ];
    });
}
