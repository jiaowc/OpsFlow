'use strict';
/**
 * 左侧菜单：「流水线配置」改名「CI/CD 配置」，「视图管理」从它的页签里拆成一级菜单 /pipeline-views。
 * - 社区版：视图管理紧跟在「用户管理」后面，不在「系统设置」分组里；
 * - 扩展（企业版操作审计 AuditUiExtension）按 after("users") 插入时，视图管理排在它后面；
 * - 旧入口 /pipeline-config#pipeline-view 落到 /pipeline-views；/pipeline-config 照常打开。
 * fixture：fixtures/menu-nav.html（真实的 dashboard.html 结构、routes.js、core.js、ui-extensions.js、pipeline.js、system.js）。
 */
const assert = require('node:assert');
const path = require('path');
const { suite } = require(path.join(__dirname, '..', '..', '..', '..', 'scripts', 'dev', 'frontend-test', 'suite'));

/** 主菜单（不含「系统设置」分组）的页面顺序 */
const TOP_LEVEL = `Array.from(document.querySelectorAll('.sidebar .menu-section > .menu-item')).map(a => a.dataset.section)`;

suite('菜单：CI/CD 配置与视图管理', '/__test__/core/menu-nav.html', ({ test }) => {
    test('「系统设置」第一项叫「CI/CD 配置」，页面标题、副标题同步，副标题不再提视图', async page => {
        const state = await page.eval(`(() => {
            applyI18n(document);
            const menu = document.querySelector('.menu-group .menu-item[data-section="pipeline-config"]');
            const section = document.getElementById('pipeline-config-section');
            return {
                menu: menu.textContent.trim(),
                title: section.querySelector('.section-header h2').textContent.trim(),
                subtitle: section.querySelector('.section-header .section-subtitle').textContent.trim(),
                routeTitle: t(OPSFLOW_CORE_ROUTES.find(r => r.section === 'pipeline-config').titleKey)
            };
        })()`);
        assert.strictEqual(state.menu, 'CI/CD 配置');
        assert.strictEqual(state.title, 'CI/CD 配置');
        assert.strictEqual(state.routeTitle, 'CI/CD 配置');
        assert.strictEqual(state.subtitle, '管理步骤、流水线模版和构建/部署模版');
    });

    test('CI/CD 配置只剩步骤、流水线模版、文件模版三个页签', async page => {
        const tabs = await page.eval(`Array.from(document.querySelectorAll('#pipeline-config-section .tab-buttons > .tab-btn')).map(b => b.dataset.tab)`);
        assert.deepStrictEqual(tabs, ['step-def', 'pipeline-mgmt', 'template']);
        assert.strictEqual(await page.eval(`!!document.querySelector('#pipeline-config-section #pipelineViewList')`), false);
    });

    test('社区版：视图管理是一级菜单，紧跟用户管理，权限沿用 pipeline_config:manage', async page => {
        const state = await page.eval(`(() => {
            applyI18n(document);
            const item = document.querySelector('.menu-item[data-section="pipeline-views"]');
            return {
                order: ${TOP_LEVEL},
                inGroup: !!item.closest('.menu-group'),
                href: item.getAttribute('href'),
                permission: item.getAttribute('data-permission'),
                label: item.textContent.trim(),
                hasIcon: !!item.querySelector('.menu-icon svg')
            };
        })()`);
        const users = state.order.indexOf('users');
        assert.ok(users >= 0, '应有用户管理菜单');
        assert.strictEqual(state.order[users + 1], 'pipeline-views', '视图管理应紧跟用户管理：' + state.order.join(','));
        assert.strictEqual(state.inGroup, false);
        assert.strictEqual(state.href, '/pipeline-views');
        assert.strictEqual(state.permission, 'pipeline_config:manage');
        assert.strictEqual(state.label, '视图管理');
        assert.strictEqual(state.hasIcon, true);
    });

    test('扩展按 after("users") 插入的菜单（企业版操作审计）排在用户管理和视图管理之间', async page => {
        const order = await page.eval(`(async () => {
            window.__uiManifest = { extensions: [{ id: 'audit', menuItems: [
                { section: 'audit', path: '/audit', labelKey: 'menu.audit', after: 'users', permission: 'audit:view', icon: '' }
            ] }] };
            await loadUiExtensions();
            return ${TOP_LEVEL};
        })()`);
        const users = order.indexOf('users');
        assert.deepStrictEqual(order.slice(users, users + 3), ['users', 'audit', 'pipeline-views'], order.join(','));
    });

    test('打开 /pipeline-views 显示视图管理页并加载视图列表，地址和标题对应', async page => {
        const state = await page.eval(`(async () => {
            window.__apiStub = { '/api/pipeline-view/list': [
                { id: 1, name: '生产视图', envName: 'prod', roleNames: ['运维'], description: '' }
            ] };
            showSection('pipeline-views', document.querySelector('.menu-item[data-section="pipeline-views"]'));
            for (let i = 0; i < 50 && !document.getElementById('pipelineViewList').textContent.includes('生产视图'); i++) {
                await new Promise(r => setTimeout(r, 20));
            }
            const section = document.getElementById('pipeline-views-section');
            return {
                active: section.classList.contains('active'),
                menuActive: document.querySelector('.menu-item[data-section="pipeline-views"]').classList.contains('active'),
                path: location.pathname,
                title: document.title,
                rows: section.querySelectorAll('#pipelineViewList tr').length,
                addBtn: !!section.querySelector('#addPipelineViewBtn')
            };
        })()`);
        assert.deepStrictEqual(state, {
            active: true, menuActive: true, path: '/pipeline-views', title: '视图管理 - OpsFlow', rows: 1, addBtn: true
        });
    });

    test('视图管理页的「新建视图」按钮打开新建弹窗', async page => {
        const called = await page.eval(`(() => {
            showSection('pipeline-views', null);
            let hit = false;
            window.showCreatePipelineViewModal = () => { hit = true; };
            document.getElementById('addPipelineViewBtn').click();
            return hit;
        })()`);
        assert.strictEqual(called, true);
    });

    test('旧入口 /pipeline-config#pipeline-view 落到视图管理页，地址改成 /pipeline-views', async page => {
        const state = await page.eval(`(() => {
            history.replaceState(null, '', '/pipeline-config#pipeline-view');
            initSectionFromUrl();
            return {
                active: document.querySelector('.content-section.active').id,
                path: location.pathname,
                hash: location.hash
            };
        })()`);
        assert.deepStrictEqual(state, { active: 'pipeline-views-section', path: '/pipeline-views', hash: '' });
    });

    test('站内链接 /pipeline-config#pipeline-view 同样落到视图管理页', async page => {
        const state = await page.eval(`(() => {
            bindMenuNavigation(); // 线上在登录成功后绑定；fixture 停在 checkAuth，这里手动绑定
            showSection('pipeline-config', null);
            const a = document.createElement('a');
            a.href = '/pipeline-config#pipeline-view';
            document.body.appendChild(a);
            a.click();
            return { active: document.querySelector('.content-section.active').id, path: location.pathname, hash: location.hash };
        })()`);
        assert.deepStrictEqual(state, { active: 'pipeline-views-section', path: '/pipeline-views', hash: '' });
    });

    test('停在 CI/CD 配置时把地址栏改成 #pipeline-view，同样落到视图管理页', async page => {
        const state = await page.eval(`(async () => {
            bindMenuNavigation();
            history.replaceState(null, '', '/pipeline-config');
            initSectionFromUrl();
            location.hash = 'pipeline-view';
            await new Promise(r => window.addEventListener('hashchange', () => setTimeout(r, 0), { once: true }));
            return { active: document.querySelector('.content-section.active').id, path: location.pathname, hash: location.hash };
        })()`);
        assert.deepStrictEqual(state, { active: 'pipeline-views-section', path: '/pipeline-views', hash: '' });
    });

    test('/pipeline-config 照常打开 CI/CD 配置，默认停在步骤管理', async page => {
        const state = await page.eval(`(() => {
            history.replaceState(null, '', '/pipeline-config');
            initSectionFromUrl();
            const section = document.querySelector('.content-section.active');
            return { active: section.id, path: location.pathname, tab: section.querySelector('.tab-btn.active').dataset.tab };
        })()`);
        assert.deepStrictEqual(state, { active: 'pipeline-config-section', path: '/pipeline-config', tab: 'step-def' });
    });

    test('没有 pipeline_config:manage 的用户看不到视图管理，直接打开地址时改到有权限的页面', async page => {
        const state = await page.eval(`(() => {
            currentUser = { authenticated: true, username: 'dev', permissions: ['pipeline:view'] };
            showSection('pipeline-views', null);
            return { active: document.querySelector('.content-section.active').id, canAccess: canAccessSection('pipeline-views') };
        })()`);
        assert.strictEqual(state.canAccess, false);
        assert.notStrictEqual(state.active, 'pipeline-views-section');
    });

    test('提示文案指向新位置；CI/CD 流水线模版的提示不再重复写成 CI/CI/CD', async page => {
        const text = await page.eval(`({ none: t('pipeline.view.noneHint'), noTpl: t('pipeline.form.noTemplates') })`);
        assert.strictEqual(text.none, '请联系管理员在「视图管理」中为你的角色分配视图权限');
        assert.strictEqual(text.noTpl, '暂无可用 CI 或 CI/CD 流水线模版，请先在「CI/CD 配置 → 流水线模版」中配置');
    });

    test('英文：菜单、页面标题和提示', async page => {
        const state = await page.eval(`(() => {
            setLocale('en');
            applyI18n(document);
            return {
                config: document.querySelector('.menu-item[data-section="pipeline-config"]').textContent.trim(),
                views: document.querySelector('.menu-item[data-section="pipeline-views"]').textContent.trim(),
                viewsTitle: document.querySelector('#pipeline-views-section .section-header h2').textContent.trim(),
                subtitle: document.querySelector('#pipeline-config-section .section-header .section-subtitle').textContent.trim(),
                none: t('pipeline.view.noneHint'),
                noTpl: t('pipeline.form.noTemplates')
            };
        })()`);
        assert.deepStrictEqual(state, {
            config: 'CI/CD Config',
            views: 'Pipeline Views',
            viewsTitle: 'Pipeline Views',
            subtitle: 'Manage steps, pipeline templates and build/deploy templates',
            none: 'Ask an administrator to grant your role access to views in "Pipeline Views"',
            noTpl: 'No CI or CI/CD pipeline templates available. Configure one in "CI/CD Config → Pipeline templates" first.'
        });
    });
});
