'use strict';
/**
 * 术语与标点（E 组 E2）：用户显示「姓名 (用户名)」（S7），常用文案按术语表（S1～S6）。
 * 文案规范的全面检查在 scripts/dev/check-i18n.js 第 5 项（规则见 scripts/dev/copy-rules.json），这里只抽查几处关键文案。
 * fixture：fixtures/copy-i18n.html。
 */
const assert = require('node:assert');
const path = require('path');
const { suite } = require(path.join(__dirname, '..', '..', '..', '..', 'scripts', 'dev', 'frontend-test', 'suite'));

suite('术语与标点', '/__test__/core/copy-i18n.html', ({ test }) => {
    test('S7：用户显示「姓名 (用户名)」，没有姓名时只显示用户名', async page => {
        const r = await page.eval(`[formatUserDisplay('张三', 'zhangsan'), formatUserDisplay(' 张三 ', 'zhangsan'), formatUserDisplay('', 'zhangsan'), formatUserDisplay(null, 'zhangsan')]`);
        assert.deepStrictEqual(r, ['张三 (zhangsan)', '张三 (zhangsan)', 'zhangsan', 'zhangsan']);
    });

    test('S1、S3、S5：流水线任务、流水线模版、编辑', async page => {
        const r = await page.eval(`[t('pipeline.form.createTitle'), t('pipeline.form.template'), t('common.modify'), t('pipeline.list.empty')]`);
        assert.deepStrictEqual(r, ['新建流水线任务', '流水线模版', '编辑', '暂无流水线任务']);
    });

    test('S8：失败原因用全角冒号', async page => {
        assert.strictEqual(await page.eval(`t('common.failedWith', { reason: 'x' })`), '操作失败：x');
    });
});
