# 配置说明

OpsFlow **只有一个配置文件** `config/application.yml`（入库），jar 里不包含 `application*.yml`。
一个 jar 适用所有环境，环境差异全部用环境变量或命令行参数注入，不再有 `application-<dev|test|prod|local>.yml`。

- **数据库等敏感项**：不要写进仓库里的这份文件。部署时写进部署目录的 `config/application.yml`（jar 包、docker 单服务，权限 600），或用环境变量 `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` 注入（compose、从源码运行）。
- **其他配置项**：直接改 `application.yml`，或用环境变量 / 命令行参数覆盖（Spring Boot 宽松绑定，如 `server.port` 对应 `SERVER_PORT`、`--server.port=18080`）。
- 加载优先级（低 → 高）：`application.yml` → 环境变量 → 命令行参数。
- **从源码运行时必须在项目根目录下启动**（容器里是 `/app`）：Spring Boot 从当前工作目录的 `config/` 读取配置；jar 包部署由 `opsflow.sh` 指定配置文件位置，不受这条限制。IDE 中运行时工作目录也要设为项目根目录（IDEA 默认即是）。

> 老版本的 `config/application-dev.yml`、`application-test.yml`、`application-prod.yml`、`application-local.yml` 已不再读取。
> 启动时如果 `config/` 下还有 `application-*.yml`，会打 WARN 提示，迁移方法见 [升级说明](../docs/UPGRADE.md)。
> `SPRING_PROFILES_ACTIVE` 仍可设置，只是不再对应任何配置文件。

## 数据库连接

| 变量 | 说明 |
|------|------|
| `DB_URL` | JDBC 地址，默认 `jdbc:mysql://127.0.0.1:3306/opsflow?...` |
| `DB_USERNAME` | 用户名，默认 `root` |
| `DB_PASSWORD` | 密码，必填 |
| `OPSFLOW_DB_MIGRATE` | 启动时是否自动执行数据库迁移，默认 `true`。设为 `false` 时启动不改库，有未执行的迁移就拒绝启动，需先执行 `scripts/database/migrate.sh` |

数据库脚本（`scripts/database/migrate.sh` 等）与应用使用同一套规则解析连接（环境变量 > `application.yml` 默认值），见 `scripts/database/db_env.sh`。

## 快速开始

```bash
export DB_PASSWORD='你的库密码'          # 库不在本机时再设 DB_URL、DB_USERNAME
mvn clean package -DskipTests
java -jar app/target/opsflow.jar         # 在项目根目录执行
```

## 服务器 / 容器 / K8s

- **jar 包**：部署包里配置放在 `config/application.yml`（和 `opsflow.jar`、`opsflow.sh` 同在部署目录下），`opsflow.sh` 启动时用 `--spring.config.location` 指向它；数据库连接直接写在这个文件里（权限 600），也可以照旧用环境变量覆盖。见 [部署文档「jar 包」](../docs/deployment/DEPLOYMENT.md#jar-包)。
- **docker 单服务**：`opsflow-docker.sh` 把部署目录的 `config/application.yml` 只读挂载到容器的 `/app/config/application.yml`（替换镜像里自带的那份）。容器内访问宿主机 MySQL 用宿主机 IP 或 `host.docker.internal`。
- **docker-compose / 自己 docker run**：镜像里自带 `config/application.yml`，数据库连接用 `-e DB_URL=...` 等环境变量传入。
- **K8s**：普通配置放 ConfigMap，`DB_PASSWORD` 放 Secret，均以环境变量注入。

## 流水线

| 变量 | 说明 |
|------|------|
| `OPSFLOW_PIPELINE_ALLOW_LOCAL_EXECUTION` | 对应 `opsflow.pipeline.allow-local-execution`。流水线模版没选构建 / 部署节点时是否在 OpsFlow 本机执行，默认 `false`：步骤直接失败并提示去模版里选节点；设为 `true` 保留旧行为（构建命令在本机执行，部署类步骤用最新一条 K8s 组件从平台直连集群） |

## 凭据加密主密钥

钥匙串、组件认证信息、节点 SSH 密码/私钥以 AES-256-GCM 加密存库，主密钥按以下顺序取得：

1. 环境变量 `OPSFLOW_SECRET_KEY`：Base64 编码的 32 字节，可用 `openssl rand -base64 32` 生成；
2. 密钥文件 `OPSFLOW_SECRET_KEY_FILE`（默认 `./data/secret.key`，相对启动目录）：不存在时首次启动自动生成，权限 600。

- 多实例或 K8s 部署请显式设置 `OPSFLOW_SECRET_KEY`（放 Secret），所有实例必须一致；
- 主密钥丢失或更换后，已保存的凭据无法解密（页面上显示为未配置），只能重新录入，请与数据库一起备份；
