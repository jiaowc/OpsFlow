-- 文案统一（E 组 E2，S13）：版本名只用「社区版」「企业版」；「凭据与组件」改名「凭据与集成」，与菜单一致。
-- 只改仍是种子原值的行（V6 / V2 写入的值），管理员自己改过的名称、描述不动；重复执行不会改第二次。

UPDATE `permission` SET `description` = '普通流水线直接构建、编辑、重建、开启推送构建时部署到生产环境；企业版开启「生产发布必须走上线任务」时不生效', `update_time` = NOW()
WHERE `code` = 'pipeline:run:prod' AND `description` = '普通流水线直接构建、编辑、重建、开启推送构建时部署到生产环境；商业版开启「生产发布必须走上线任务」时不生效';

UPDATE `permission` SET `name` = '凭据与集成', `update_time` = NOW()
WHERE `code` = 'credential:manage' AND `name` = '凭据与组件';
