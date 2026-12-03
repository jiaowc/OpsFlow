'use strict';
/**
 * 前端测试用的浏览器：启动系统里的 Chrome / Chromium（headless），经 --remote-debugging-pipe 用 CDP 控制。
 * 不依赖任何 npm 包；只用 Target / Page / Runtime / Input 四个协议域。
 *
 * 找浏览器的顺序：环境变量 CHROME_BIN → macOS 默认安装路径 → PATH 里的 google-chrome / chromium。
 * 环境变量：
 *   CHROME_BIN                          浏览器可执行文件
 *   OPSFLOW_FRONTEND_TEST_HEADED=1      显示浏览器窗口（调试用）
 *
 * CDP 事件由浏览器生成（Input.dispatchKeyEvent / insertText / dispatchMouseEvent），isTrusted 为 true，
 * 和用户真实操作一致；页面里用 dispatchEvent 派发的事件则不是。
 */
const { spawn, execFileSync } = require('child_process');
const fs = require('fs');
const os = require('os');
const path = require('path');

const MAC_PATHS = [
    '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
    '/Applications/Chromium.app/Contents/MacOS/Chromium'
];
const PATH_NAMES = ['google-chrome', 'google-chrome-stable', 'chromium', 'chromium-browser'];

function findChrome() {
    if (process.env.CHROME_BIN) {
        return fs.existsSync(process.env.CHROME_BIN) ? process.env.CHROME_BIN : null;
    }
    const mac = MAC_PATHS.find(p => fs.existsSync(p));
    if (mac) return mac;
    for (const name of PATH_NAMES) {
        for (const dir of (process.env.PATH || '').split(path.delimiter).filter(Boolean)) {
            const candidate = path.join(dir, name);
            if (fs.existsSync(candidate)) return candidate;
        }
    }
    return null;
}

function chromeVersion(bin) {
    try {
        return execFileSync(bin, ['--version'], { encoding: 'utf8', timeout: 10000 }).trim();
    } catch (e) {
        return '(无法获取版本：' + e.message + ')';
    }
}

const DEFAULT_TIMEOUT = 5000;
/** 关浏览器时等主进程退出的上限，超过就强制结束 */
const EXIT_TIMEOUT = 5000;

/** 超时用的等待（配合 Promise.race）：计时器 unref，竞争结束后不会拖住进程退出 */
function delay(ms, value) {
    return new Promise(resolve => setTimeout(() => resolve(value), ms).unref());
}

/** 测试默认的浏览器语言，OPSFLOW_FRONTEND_TEST_LANG 可改 */
const DEFAULT_LANG = 'zh-CN';

async function launch() {
    const bin = findChrome();
    if (!bin) {
        throw new Error('找不到 Chrome / Chromium，请安装或设置 CHROME_BIN');
    }
    const userDataDir = fs.mkdtempSync(path.join(os.tmpdir(), 'opsflow-frontend-chrome-'));
    const args = [
        '--remote-debugging-pipe',
        '--no-first-run',
        '--no-default-browser-check',
        '--disable-extensions',
        '--window-size=1280,800',
        '--user-data-dir=' + userDataDir
    ];
    if (process.env.OPSFLOW_FRONTEND_TEST_HEADED !== '1') args.unshift('--headless=new');
    // 浏览器语言（navigator.language）：页面没存过语言时按它选中英文，测试按中文文案断言，所以默认固定为中文，
    // 不跟随系统（CI 的 Chrome 是英文）。Linux 上 --lang 决定界面语言；macOS 上 --lang 不生效，
    // navigator.language 由 --accept-lang 决定，两个都传
    const lang = process.env.OPSFLOW_FRONTEND_TEST_LANG || DEFAULT_LANG;
    args.push('--lang=' + lang, '--accept-lang=' + lang);
    // 容器里以 root 运行时 Chrome 的沙箱起不来
    if (typeof process.getuid === 'function' && process.getuid() === 0) args.push('--no-sandbox');
    args.push('about:blank');

    // fd 3：写给浏览器；fd 4：浏览器写回。消息是以 \0 结尾的 JSON
    const proc = spawn(bin, args, { stdio: ['ignore', 'ignore', 'pipe', 'pipe', 'pipe'] });
    let stderr = '';
    proc.stderr.on('data', d => { stderr = (stderr + d).slice(-4000); });

    let nextId = 0;
    let buffer = '';
    const pending = new Map();
    const listeners = new Set();
    const exited = new Promise(resolve => proc.once('exit', resolve));
    exited.then(code => {
        for (const { reject } of pending.values()) reject(new Error('浏览器已退出（' + code + '）：' + stderr));
        pending.clear();
    });
    proc.stdio[4].on('data', chunk => {
        buffer += chunk;
        let end;
        while ((end = buffer.indexOf('\0')) >= 0) {
            const message = JSON.parse(buffer.slice(0, end));
            buffer = buffer.slice(end + 1);
            if (message.id && pending.has(message.id)) {
                const { resolve, reject, method } = pending.get(message.id);
                pending.delete(message.id);
                if (message.error) reject(new Error(method + ': ' + message.error.message));
                else resolve(message.result);
            } else {
                listeners.forEach(fn => fn(message));
            }
        }
    });
    proc.stdio[3].on('error', () => {});

    const send = (method, params, sessionId) => new Promise((resolve, reject) => {
        const id = ++nextId;
        pending.set(id, { resolve, reject, method });
        proc.stdio[3].write(JSON.stringify({ id, method, params: params || {}, sessionId }) + '\0');
    });

    let sessionId;
    const call = (method, params) => send(method, params, sessionId);
    const pageEvent = (name, fn) => {
        const listener = m => { if (m.sessionId === sessionId && m.method === name) fn(m.params); };
        listeners.add(listener);
        return () => listeners.delete(listener);
    };
    try {
        const { targetId } = await send('Target.createTarget', { url: 'about:blank' });
        ({ sessionId } = await send('Target.attachToTarget', { targetId, flatten: true }));
        await call('Page.enable');
        await call('Runtime.enable');
    } catch (error) {
        // 浏览器已经起来了：先关掉它、删掉临时目录再报错，否则 Chrome 进程（连着管道）会让 node 一直不退出
        await close();
        throw error;
    }

    // 页面里的未捕获异常和 console.error，失败时附在报错里
    let pageErrors = [];
    pageEvent('Runtime.exceptionThrown', p => {
        const d = p.exceptionDetails;
        pageErrors.push((d.exception && d.exception.description) || d.text);
    });
    pageEvent('Runtime.consoleAPICalled', p => {
        if (p.type === 'error') pageErrors.push(p.args.map(a => a.value !== undefined ? a.value : a.description).join(' '));
    });

    async function evaluate(expression) {
        const r = await call('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true, userGesture: true });
        if (r.exceptionDetails) {
            const d = r.exceptionDetails;
            throw new Error('页面脚本出错：' + ((d.exception && d.exception.description) || d.text));
        }
        return r.result.value;
    }

    const page = {
        /** 打开地址并等 load 事件；清空上一页收集的页面错误 */
        async goto(url) {
            pageErrors = [];
            let off;
            const loaded = new Promise(resolve => { off = pageEvent('Page.loadEventFired', resolve); });
            const r = await call('Page.navigate', { url });
            if (r.errorText) { off(); throw new Error('打开 ' + url + ' 失败：' + r.errorText); }
            await loaded;
            off();
        },
        /** 在页面全局作用域执行表达式，返回可 JSON 序列化的结果（Promise 会等待） */
        eval: evaluate,
        /** 轮询直到表达式为真，超时报错（不用固定 sleep） */
        async waitFor(expression, timeout) {
            const deadline = Date.now() + (timeout || DEFAULT_TIMEOUT);
            for (;;) {
                if (await evaluate(expression)) return;
                if (Date.now() > deadline) throw new Error('等待超时：' + expression);
                await new Promise(r => setTimeout(r, 20));
            }
        },
        /** 按一次键（真实键盘事件），key 如 'Escape'、'Enter'、'Backspace'、'Tab' */
        async press(key) {
            const info = KEYS[key];
            if (!info) throw new Error('未登记的按键：' + key);
            await call('Input.dispatchKeyEvent', { type: 'rawKeyDown', key, code: info.code, windowsVirtualKeyCode: info.keyCode });
            await call('Input.dispatchKeyEvent', { type: 'keyUp', key, code: info.code, windowsVirtualKeyCode: info.keyCode });
        },
        /** 在当前焦点处输入文字（真实 input 事件） */
        async type(text) {
            await call('Input.insertText', { text });
        },
        /** 鼠标点击匹配选择器的第一个元素的中心 */
        async click(selector) {
            const point = await evaluate(`(() => {
                const el = document.querySelector(${JSON.stringify(selector)});
                if (!el) return null;
                el.scrollIntoView({ block: 'center' });
                const r = el.getBoundingClientRect();
                return [r.x + r.width / 2, r.y + r.height / 2];
            })()`);
            if (!point) throw new Error('找不到要点击的元素：' + selector);
            for (const type of ['mousePressed', 'mouseReleased']) {
                await call('Input.dispatchMouseEvent', { type, x: point[0], y: point[1], button: 'left', clickCount: 1 });
            }
        },
        /** 截图到文件（PNG） */
        async screenshot(file) {
            const { data } = await call('Page.captureScreenshot', { format: 'png' });
            fs.mkdirSync(path.dirname(file), { recursive: true });
            fs.writeFileSync(file, Buffer.from(data, 'base64'));
            return file;
        },
        /** 本页加载以来收集到的未捕获异常和 console.error */
        errors: () => pageErrors.slice()
    };

    /** 关浏览器并删临时目录；不会抛异常（收尾出问题不能让测试失败或卡住） */
    async function close() {
        try {
            await Promise.race([send('Browser.close'), delay(2000)]);
        } catch (e) {
            // 浏览器已退出
        }
        if (proc.exitCode === null && proc.signalCode === null) proc.kill();
        if (!await Promise.race([exited.then(() => true), delay(EXIT_TIMEOUT, false)])) {
            proc.kill('SIGKILL');
            await Promise.race([exited, delay(2000)]);
        }
        try {
            // 主进程退出后，Chrome 的子进程（网络服务等）可能还在往目录里写最后几个文件，
            // 删到一半撞上就是 ENOTEMPTY：可重试的错误重试几次
            fs.rmSync(userDataDir, { recursive: true, force: true, maxRetries: 5, retryDelay: 200 });
        } catch (e) {
            // 只是临时目录没删干净，不影响测试结论
            console.warn('[frontend-test] 删除浏览器临时目录失败（不影响测试结果）：' + userDataDir + '：' + e.message);
        }
    }

    return { page, close, bin };
}

const KEYS = {
    Escape: { code: 'Escape', keyCode: 27 },
    Enter: { code: 'Enter', keyCode: 13 },
    Backspace: { code: 'Backspace', keyCode: 8 },
    Tab: { code: 'Tab', keyCode: 9 }
};

module.exports = { launch, findChrome, chromeVersion };
