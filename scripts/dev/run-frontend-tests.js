#!/usr/bin/env node
/**
 * 跑前端自动化测试（真实浏览器里加载页面脚本，不改任何文件）。
 *
 *   node scripts/dev/run-frontend-tests.js
 *   node scripts/dev/run-frontend-tests.js --ext-module <模块目录>   连扩展模块的测试一起跑（可写多次；不指定时自动发现，见 ext-modules.js）
 *   node scripts/dev/run-frontend-tests.js --headed                  显示浏览器窗口（调试用）
 *   node scripts/dev/run-frontend-tests.js <测试文件>...             只跑指定的文件
 *
 * 测试文件：core/src/test/js/、各扩展模块 src/test/js/ 和测试框架自测 frontend-test/test/ 下的 *.test.js（fixtures/ 目录除外）。
 * 写法见 frontend-test/suite.js。需要 Node 20 及以上和本机的 Chrome / Chromium（CHROME_BIN 可指定）。
 *
 * 退出码：0 全部通过（标了 todo 的已知问题不算失败）；1 有用例失败；2 环境问题（Node 版本过低、找不到浏览器、没有测试文件）。
 */
'use strict';

const fs = require('fs');
const path = require('path');
const { spawnSync } = require('child_process');
const { findExtModules, moduleLabel } = require('./ext-modules');
const { findChrome, chromeVersion } = require('./frontend-test/browser');

const MIN_NODE_MAJOR = 20;
const repoRoot = path.resolve(__dirname, '..', '..');
const TEST_DIR = path.join('src', 'test', 'js');

function fail(message) {
    console.error(message);
    process.exit(2);
}

const major = Number(process.versions.node.split('.')[0]);
if (major < MIN_NODE_MAJOR) {
    fail(`前端测试需要 Node ${MIN_NODE_MAJOR} 及以上（当前 ${process.version}）`);
}

let parsed;
try {
    parsed = findExtModules(repoRoot, process.argv.slice(2));
} catch (e) {
    fail(e.message);
}
const { modules } = parsed;
let headed = false;
const explicitFiles = [];
for (const arg of parsed.args) {
    if (arg === '--headed') headed = true;
    else if (arg.startsWith('-')) fail('不认识的参数：' + arg);
    else explicitFiles.push(path.resolve(arg));
}

function collect(dir) {
    if (!fs.existsSync(dir)) return [];
    const out = [];
    for (const entry of fs.readdirSync(dir, { withFileTypes: true }).sort((a, b) => a.name.localeCompare(b.name))) {
        const full = path.join(dir, entry.name);
        if (entry.isDirectory()) {
            if (entry.name !== 'fixtures') out.push(...collect(full));
        } else if (entry.name.endsWith('.test.js')) {
            out.push(full);
        }
    }
    return out;
}

const roots = [{ label: 'core', dir: path.join(repoRoot, 'core', TEST_DIR) }]
    .concat(modules.map(m => ({ label: moduleLabel(repoRoot, m), dir: path.join(m.dir, TEST_DIR) })))
    // 测试框架自己的测试（收尾出问题时进程也要退出等），和页面测试一起跑
    .concat([{ label: '测试框架', dir: path.join(__dirname, 'frontend-test', 'test') }]);
const files = explicitFiles.length ? explicitFiles : roots.flatMap(r => collect(r.dir));
if (!files.length) {
    fail('没有找到测试文件（' + roots.map(r => path.relative(repoRoot, r.dir) || r.dir).join('、') + '）');
}
for (const f of files) {
    if (!fs.existsSync(f)) fail('测试文件不存在：' + f);
}

const chrome = findChrome();
if (!chrome) {
    fail('找不到 Chrome / Chromium。安装后重试，或用 CHROME_BIN 指定可执行文件'
        + (process.env.CHROME_BIN ? '（当前 CHROME_BIN=' + process.env.CHROME_BIN + ' 不存在）' : ''));
}

console.log('Node ' + process.version + '，' + chromeVersion(chrome) + '（' + chrome + '）');
console.log('模块：' + roots.map(r => r.label).join('、') + '；测试文件 ' + files.length + ' 个');

const env = Object.assign({}, process.env, {
    CHROME_BIN: chrome,
    // 子进程里的静态服务按同一份模块清单挂载 /ext/ 和 fixture
    OPSFLOW_EXT_MODULES: modules.map(m => m.dir).join(path.delimiter)
});
if (headed) env.OPSFLOW_FRONTEND_TEST_HEADED = '1';

const result = spawnSync(process.execPath, ['--test', '--test-reporter=spec', ...files], {
    cwd: repoRoot,
    env,
    stdio: 'inherit'
});
if (result.error) fail('启动 node --test 失败：' + result.error.message);
process.exit(result.status === 0 ? 0 : 1);
