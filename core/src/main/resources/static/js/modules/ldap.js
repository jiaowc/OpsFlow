// LDAP 登录配置（社区版）

const LDAP_TEXT_FIELDS = ['url', 'bindDn', 'baseDn', 'userFilter', 'usernameAttribute', 'nameAttribute',
    'emailAttribute', 'connectTimeoutMs', 'readTimeoutMs'];
const LDAP_BOOL_FIELDS = ['enabled', 'startTls', 'skipCertVerify'];

function ldapForm() {
    return document.getElementById('ldapConfigForm');
}

// 默认角色下拉框里各角色是否含「全部权限 *」（按角色代码），选中时提示、保存前确认
let ldapWildcardRoles = new Set();

function ldapDefaultRoleIsWildcard() {
    const select = document.getElementById('ldapDefaultRole');
    return !!select && ldapWildcardRoles.has(select.value);
}

/** 选中的默认角色含 * 时，在下拉框下方显示红字提示（提示节点按需创建在下拉框后面） */
function updateLdapDefaultRoleWarning() {
    const select = document.getElementById('ldapDefaultRole');
    if (!select) return;
    let warning = document.getElementById('ldapDefaultRoleWarning');
    if (!warning) {
        warning = document.createElement('small');
        warning.id = 'ldapDefaultRoleWarning';
        warning.className = 'ldap-role-warning';
        warning.setAttribute('role', 'alert');
        select.insertAdjacentElement('afterend', warning);
        select.addEventListener('change', updateLdapDefaultRoleWarning);
    }
    warning.textContent = t('ldap.form.wildcardRoleWarning');
    warning.hidden = !ldapDefaultRoleIsWildcard();
}

async function loadLdapRoles(selected) {
    const select = document.getElementById('ldapDefaultRole');
    if (!select) return;
    let roles = [];
    try {
        const resp = await fetch('/api/role/list');
        if (resp.ok) {
            const data = await resp.json();
            roles = Array.isArray(data) ? data : (data && Array.isArray(data.records) ? data.records : []);
        }
    } catch (e) {
        roles = [];
    }
    const options = [('<option value="">' + t('ldap.form.noRole') + '</option>')];
    const codes = new Set();
    ldapWildcardRoles = new Set();
    roles.forEach(r => {
        if (!r || !r.code) return;
        codes.add(r.code);
        if ((r.permissions || []).some(p => p && p.code === '*')) {
            ldapWildcardRoles.add(r.code);
        }
        // 后端标了 grantable=false（角色里有自己没有的权限）的不能选；已保存的当前值保持可选，避免显示不出来
        const locked = r.grantable === false && r.code !== selected;
        const lockAttrs = locked ? ` disabled title="${escapeHtml(t('ldap.form.roleNotGrantable'))}"` : '';
        options.push(`<option value="${escapeHtml(r.code)}"${lockAttrs}>${escapeHtml(r.name || r.code)}（${escapeHtml(r.code)}）</option>`);
    });
    // 没有读角色列表的权限时，至少保留当前值
    if (selected && !codes.has(selected)) {
        options.push(`<option value="${escapeHtml(selected)}">${escapeHtml(selected)}</option>`);
    }
    select.innerHTML = options.join('');
    select.value = selected || '';
    updateLdapDefaultRoleWarning();
}

function fillLdapForm(cfg) {
    const form = ldapForm();
    if (!form || !cfg) return;
    LDAP_TEXT_FIELDS.forEach(name => {
        if (form.elements[name]) form.elements[name].value = cfg[name] != null ? cfg[name] : '';
    });
    LDAP_BOOL_FIELDS.forEach(name => {
        if (form.elements[name]) form.elements[name].checked = cfg[name] === true || cfg[name] === 'true';
    });
    form.elements.bindPassword.value = '';
    form.elements.bindPassword.placeholder = cfg.hasBindPassword ? t('ldap.form.passwordSet') : t('ldap.form.passwordUnset');
    form.elements.clearBindPassword.checked = false;
}

async function loadLdapPage() {
    const form = ldapForm();
    if (!form) return;
    showLdapResult(null);
    try {
        const resp = await fetch('/api/ldap/config');
        const cfg = await resp.json().catch(() => ({}));
        if (!resp.ok) {
            notify(cfg.message || (t('ldap.msg.loadFailed') + ' HTTP ' + resp.status));
            return;
        }
        fillLdapForm(cfg);
        await loadLdapRoles(cfg.defaultRole || '');
    } catch (e) {
        notify(t('ldap.msg.loadFailed') + ': ' + (e.message || e));
    }
}

function collectLdapForm() {
    const form = ldapForm();
    const body = {};
    LDAP_TEXT_FIELDS.forEach(name => {
        if (form.elements[name]) body[name] = form.elements[name].value.trim();
    });
    LDAP_BOOL_FIELDS.forEach(name => {
        if (form.elements[name]) body[name] = form.elements[name].checked;
    });
    body.defaultRole = form.elements.defaultRole.value;
    // 只在填写了新密码时提交，留空表示沿用已保存的
    if (form.elements.bindPassword.value) {
        body.bindPassword = form.elements.bindPassword.value;
    }
    body.clearBindPassword = form.elements.clearBindPassword.checked;
    return body;
}

function showLdapResult(result) {
    const box = document.getElementById('ldapTestResult');
    if (!box) return;
    if (!result) {
        box.style.display = 'none';
        box.textContent = '';
        return;
    }
    const ok = !!result.success;
    box.style.display = 'block';
    box.style.background = ok ? '#ecfdf5' : '#fef2f2';
    box.style.color = ok ? '#047857' : '#b91c1c';
    let text = (ok ? '✓ ' : '✗ ') + (result.message || (ok ? t('ldap.result.ok') : t('ldap.result.failed')));
    if (result.user) {
        text += `\nDN: ${result.user.dn || '-'}\n${t('ldap.result.username')}: ${result.user.username || '-'}`
            + `\n${t('ldap.result.realName')}: ${result.user.realName || '-'}\n${t('ldap.result.email')}: ${result.user.email || '-'}`;
    }
    box.textContent = text;
}

// 测试连接、保存进行中时再点不重复发请求（runExclusive 见 utils.js）
function testLdapConnection(button) {
    return runExclusive('ldap-test', () => doTestLdapConnection(), button);
}

async function doTestLdapConnection() {
    const body = collectLdapForm();
    body.testUsername = (document.getElementById('ldapTestUsername').value || '').trim();
    body.testPassword = document.getElementById('ldapTestPassword').value || '';
    showLdapResult({ success: true, message: t('ldap.msg.testing') });
    try {
        const resp = await fetch('/api/ldap/test', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
        });
        const data = await resp.json().catch(() => ({}));
        if (!resp.ok) {
            showLdapResult({ success: false, message: data.message || (t('ldap.msg.testFailed') + ' HTTP ' + resp.status) });
            return;
        }
        showLdapResult(data);
    } catch (e) {
        showLdapResult({ success: false, message: t('ldap.msg.testFailed') + ': ' + (e.message || e) });
    } finally {
        document.getElementById('ldapTestPassword').value = '';
    }
}

function saveLdapConfig(event) {
    // 阻止表单默认提交放在锁外面：被忽略的重复提交也不能真的提交表单
    if (event) event.preventDefault();
    return runExclusive('ldap-save', () => doSaveLdapConfig(), event && event.submitter);
}

async function doSaveLdapConfig() {
    const form = ldapForm();
    if (form.elements.skipCertVerify.checked && form.elements.enabled.checked
        && !await confirmDialog(t('ldap.msg.insecureConfirm'))) {
        return;
    }
    if (ldapDefaultRoleIsWildcard() && !await confirmDialog(t('ldap.msg.wildcardRoleConfirm'))) {
        return;
    }
    try {
        const resp = await fetch('/api/ldap/config', {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(collectLdapForm())
        });
        const data = await resp.json().catch(() => ({}));
        if (!resp.ok) {
            notify(data.message || (t('common.saveFailed') + ' HTTP ' + resp.status));
            return;
        }
        fillLdapForm(data);
        await loadLdapRoles(data.defaultRole || '');
        notify(t('ldap.msg.saved'));
    } catch (e) {
        notify((t('common.saveFailed') + ': ') + (e.message || e));
    }
}

window.loadLdapPage = loadLdapPage;
// 登录方式页的 LDAP 页签：切到该页签（含进入页面时默认激活）时加载配置
if (typeof registerConfigTabLoader === 'function') {
    registerConfigTabLoader('ldap', loadLdapPage);
}
window.testLdapConnection = testLdapConnection;
window.saveLdapConfig = saveLdapConfig;
