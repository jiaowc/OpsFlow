'use strict';
/**
 * 表单弹窗排版（宽度分档 + 两列栅格）：新建/编辑流水线任务、服务、节点、用户都用 md 640 档和 .form-grid：
 * - 弹窗 640 宽，没有横向滚动；
 * - 两列里的控件不宽于自己那一格，短下拉（环境、分支类型）不超过 200；
 * - 防回归：md 档表单里不占整行（非 .span-all）的下拉框都不超过 400，不再拉成 592/752 的长条；
 * - 视觉顺序与 DOM 顺序（Tab 顺序）一致：两列靠改模板顺序实现，不用 CSS order；
 * - 流水线任务表单不再自带 max-height/overflow，避免弹窗里出现两层滚动条。
 * fixture：fixtures/modal-layout.html（真实的 i18n、core.js、utils.js、ui.js、pipeline/services/projects/nodes/users.js、style.css），
 * 测试浏览器窗口 1280 宽。
 */
const assert = require('node:assert');
const path = require('path');
const { suite } = require(path.join(__dirname, '..', '..', '..', '..', 'scripts', 'dev', 'frontend-test', 'suite'));

/** 换掉 fetch：GET 按地址前缀（最长匹配）应答，没登记的返回空数组；写请求一律不发出 */
async function stub(page) {
    await page.eval(`(() => {
        currentUser = { authenticated: true, username: 'admin', permissions: ['*'] };
        window.canPipeline = () => true;
        window.hasPermission = () => true;
        window.notify = () => {};
        window.getServicesList = async () => [{ id: 3, name: 'order-service', code: 'order-service', status: 1 }];
        const answers = {
            '/api/pipeline/list': [{ id: 8, name: '后端构建部署', description: 'Maven 构建、推镜像、K8s 部署', pipelineType: 'cicd', status: 1 }],
            '/api/build/envs': [{ id: 5, name: 'dev' }, { id: 6, name: 'prod' }],
            '/api/pipeline-run/7': { id: 7, envId: 5, serviceId: 3, pipelineTemplateId: 8, gitType: 'branch', branch: 'main', editable: true },
            '/api/service/4': { id: 4, projectId: 1, name: 'order-service', serviceType: 'backend', servicePort: 8080,
                gitRepoPath: 'shop/order-service', componentId: 2, ownerUserId: 1, status: 1 },
            '/api/node/2': { id: 2, name: 'build-01', nodeType: 'build', label: 'java', host: '10.0.0.8', port: 22,
                workDir: '/data/opsflow', authType: 'password', username: 'root' },
            '/api/user/1': { id: 1, username: 'dev1', realName: '张三', email: 'dev1@example.com', source: 'local', status: 1, roleIds: [1] },
            '/api/role/list': [{ id: 1, name: '管理员' }, { id: 2, name: '开发者' }]
        };
        window.fetch = (url, opts) => {
            const u = String(url);
            if (opts && opts.method && opts.method !== 'GET') return new Promise(() => {});
            const key = Object.keys(answers).sort((a, b) => b.length - a.length).find(k => u.startsWith(k));
            return Promise.resolve(new Response(JSON.stringify(key ? answers[key] : [])));
        };
        return true;
    })()`);
}

/** 打开弹窗后量：弹窗宽、横向滚动、栅格里每格和控件的宽度、视觉顺序与 DOM 顺序 */
async function measure(page, openScript, formId) {
    await stub(page);
    return page.eval(`(async () => {
        await (${openScript});
        await new Promise(r => setTimeout(r, 200));
        const modal = document.querySelector('#modalContainer .modal');
        const form = document.getElementById(${JSON.stringify(formId)});
        const visible = el => el.offsetParent !== null && el.getBoundingClientRect().width > 0;
        const grid = form && (form.classList.contains('form-grid') ? form : form.querySelector('.form-grid'));
        const cells = grid ? [...grid.querySelectorAll('.form-item')].filter(visible) : [];
        const controls = cells.flatMap(cell => [...cell.querySelectorAll('input:not([type=hidden]):not([type=checkbox]), select, textarea, .searchable-select')]
            .filter(visible)
            .filter(el => el.closest('.form-item') === cell)
            .map(el => ({
                name: el.getAttribute('name') || el.id || el.className,
                tag: el.tagName.toLowerCase(),
                width: Math.round(el.getBoundingClientRect().width),
                cellWidth: Math.round(cell.getBoundingClientRect().width),
                spanAll: !!cell.closest('.span-all')
            })));
        // 视觉顺序：按行（top，取整到 4px）再按列（left）排，与 DOM 顺序比
        const order = cells.map((cell, i) => {
            const r = cell.getBoundingClientRect();
            return { i, top: Math.round(r.top / 4), left: Math.round(r.left) };
        });
        const visual = order.slice().sort((a, b) => a.top - b.top || a.left - b.left).map(o => o.i);
        return {
            width: Math.round(modal.getBoundingClientRect().width),
            hScroll: modal.scrollWidth > modal.clientWidth + 1,
            hasGrid: !!grid,
            controls,
            domOrder: order.map(o => o.i),
            visualOrder: visual,
            formOverflow: form ? getComputedStyle(form).overflowY : null,
            formMaxHeight: form ? form.style.maxHeight : null
        };
    })()`);
}

/** 公共断言：md 640、无横向滚动、有两列栅格、控件不超格、非整行下拉 ≤ 400、视觉顺序 = DOM 顺序 */
function assertMdGrid(s, label) {
    assert.strictEqual(s.width, 640, label + ' 弹窗应为 md 640：' + s.width);
    assert.strictEqual(s.hScroll, false, label + ' 不应横向滚动');
    assert.strictEqual(s.hasGrid, true, label + ' 应使用 .form-grid 两列');
    for (const c of s.controls) {
        assert.ok(c.width <= c.cellWidth + 1, `${label} ${c.name} 宽 ${c.width}，超出所在格 ${c.cellWidth}`);
        if (c.tag === 'select' && !c.spanAll) {
            assert.ok(c.width <= 400, `${label} ${c.name} 下拉宽 ${c.width}，不应超过 400`);
        }
    }
    assert.deepStrictEqual(s.visualOrder, s.domOrder, label + ' 视觉顺序应与 DOM（Tab）顺序一致');
}

const byName = (s, name) => s.controls.find(c => c.name === name);

suite('表单弹窗排版：宽度分档与两列栅格', '/__test__/core/modal-layout.html', ({ test }) => {
    test('新建流水线任务：md 640，两列「环境｜服务」「分支类型｜分支」，环境和分支类型不超过 200', async page => {
        const s = await measure(page, 'showCreatePipelineTaskModal()', 'createPipelineTaskForm');
        assertMdGrid(s, '新建流水线任务');
        assert.ok(byName(s, 'envId').width <= 200, '环境下拉 ' + byName(s, 'envId').width);
        assert.ok(byName(s, 'gitType').width <= 200, '分支类型下拉 ' + byName(s, 'gitType').width);
        assert.notStrictEqual(s.formOverflow, 'auto', '表单本身不应再有滚动条（由弹窗统一滚动）');
        assert.strictEqual(s.formMaxHeight, '');
    });

    test('编辑流水线任务：同样是 md 640 两列', async page => {
        const s = await measure(page, 'showEditPipelineTaskModal(7)', 'editPipelineTaskForm');
        assertMdGrid(s, '编辑流水线任务');
        assert.ok(byName(s, 'envId').width <= 200);
    });

    test('新建、编辑服务：md 640 两列', async page => {
        assertMdGrid(await measure(page, 'Promise.resolve(showCreateServiceModal())', 'createServiceForm'), '新建服务');
        const edit = await measure(page, 'editService(4)', 'editServiceForm');
        assertMdGrid(edit, '编辑服务');
        assert.ok(byName(edit, 'status'), '编辑服务应有状态');
    });

    test('新建、编辑节点：md 640 两列，端口窄于主机', async page => {
        const create = await measure(page, 'Promise.resolve(showCreateNodeModal())', 'createNodeForm');
        assertMdGrid(create, '新建节点');
        assert.ok(byName(create, 'port').width < byName(create, 'host').width, '端口应窄于主机地址');
        assertMdGrid(await measure(page, 'editNode(2)', 'editNodeForm'), '编辑节点');
    });

    test('新建、编辑用户：md 640 两列', async page => {
        assertMdGrid(await measure(page, 'showAddUserModal()', 'addUserForm'), '新建用户');
        assertMdGrid(await measure(page, 'editUser(1)', 'editUserForm'), '编辑用户');
    });
});
