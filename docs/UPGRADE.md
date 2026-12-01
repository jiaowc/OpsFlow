# 升级说明

升级步骤见 [部署文档「升级」](deployment/DEPLOYMENT.md#升级)：备份数据库和 `./data` → 换新版本 → 启动时自动迁移。本文只列**行为和接口的变化**。

## 1.1.4（2026-12-01）

**有数据库迁移 V8**（升级时自动执行，只改仍是出厂内容的默认模版和步骤，见下面「数据库迁移 V8」）；回退可以直接换回 1.1.3 镜像，不用改库（Flyway 不回滚 V8，留着不影响旧版本运行）。

> **升级前必看：** 如果在已有 Harbor 组件之后又添加通用 Registry 组件且没设默认仓库，新组件会成为默认，`${harbor}` 的值随之改变；构建、推送步骤的日志和报错里「Harbor」改为「镜像仓库」，按这些文字匹配告警的规则要改。细节见下面「支持多种镜像仓库」。

- **支持多种镜像仓库**（社区版和企业版共用，没有数据库迁移）：
  - 组件类型新增「Docker Registry（通用 v2）」（`registry_v2`，适用于阿里云 ACR、腾讯云 TCR、Docker Hub、Nexus、GHCR、自建 registry:2 等）。原来的 Harbor 组件、`${harbor}` 变量、`/api/harbor/*` 接口、`harborProject` 参数、K8s 模版里的 `harbor-registry-secret` 都不变，老数据和老流水线不用改。用法见 [使用文档「镜像仓库组件」](USAGE.md#镜像仓库组件)。
  - **默认仓库**：组件列表可以把一个镜像仓库组件「设为默认」，存在系统配置 `image_registry` / `defaultComponentId` 里。不设时规则和以前一样：用最新添加的启用的镜像仓库组件（以前只找 Harbor）。注意：升级后如果在已有 Harbor 之后又添加了 registry_v2 组件且没设默认，新组件会成为默认，`${harbor}` 的值随之改变；只想保留 Harbor 时，把 Harbor 设为默认即可。
  - Docker 构建命令新增变量 `${registry}`，与 `${harbor}` 同值；构建步骤的输出新增 `registry`，原来的 `harbor`、`harborRegistry` 照旧输出。Harbor 组件的 `${harbor}` 仍只取主机；registry_v2 组件会带上地址里的路径前缀（如 `docker.io/myorg`）。
  - 新增接口 `/api/registry/*`：`registry`、`capabilities`（默认仓库的类型、能否浏览命名空间）、`types`、`PUT default`（设默认仓库，需要 `credential:manage`）、`namespaces`、`namespaces/{ns}/repositories`、`.../{repo}/tags`、`service/{name}/versions?namespace=`。`/api/harbor/*` 保留，路径和返回结构不变，内部也改为用默认仓库。
  - 企业版上线任务改用 `/api/registry/*`，表单里「Harbor 项目」改名「镜像命名空间」；默认仓库是 registry_v2 时（不能列出仓库），这一项改为手动填写。
  - 文案变化：构建、推送步骤的日志和报错，以及上线前的镜像校验，「Harbor」改为「镜像仓库」，例如「镜像仓库地址未配置，请在「凭据与组件」中添加镜像仓库组件（Harbor 或 Docker Registry）」「镜像仓库中找不到以下镜像（或镜像仓库暂时无法访问）」。按这些文字匹配告警的规则要改。
  - Harbor 凭据改为每次使用时读取，以前会一直缓存到重启；现在改了钥匙串里的密码后立即生效。
  - 镜像仓库的 HTTP 调用超时可在 `config/application-local.yml` 里配置：`opsflow.registry.connect-timeout-ms`（默认 5000）、`opsflow.registry.read-timeout-ms`（默认 30000）；每个镜像最多列出的标签数 `opsflow.registry.max-tags`（默认 1000）。
  - 回退：换回旧版本镜像即可，不用改库。旧版本只认 Harbor 组件，registry_v2 组件会被忽略：没有 Harbor 组件时构建报「Harbor 地址未配置，请在组件管理中配置 Harbor 组件」，有的话会改推到最新的 Harbor；系统配置里的 `image_registry` 记录留着不影响旧版本。
- **版本号改由根目录 `VERSION` 文件声明**（只影响从源码构建的人）：父 POM 和各模块的版本改为 Maven 的 CI friendly 写法 `${revision}`，实际值是父 POM 的 `<revision>` 属性，必须与 `VERSION` 一致。`mvn install` 装到本地仓库的 pom 由 flatten-maven-plugin（固定 1.7.3）把 `${revision}` 换成实际版本；构建时各模块目录下生成的 `.flattened-pom.xml` 已加入 `.gitignore`。构建产物名、镜像和运行时版本号（`/api/health`）都不变。没有网络的构建环境要先缓存 `org.codehaus.mojo:flatten-maven-plugin:1.7.3`。回退：把各 pom 的 `${revision}` 改回具体版本号、删掉 flatten 插件即可。
- **自己构建镜像时的版本标签**：`Dockerfile`、`Dockerfile.allinone` 的 `ARG OPSFLOW_VERSION` 默认值由具体版本改为 `dev`。不传 `--build-arg OPSFLOW_VERSION="$(cat VERSION)"` 时镜像的 `org.opencontainers.image.version` 标签是 `dev`，运行和 `/api/health` 的版本不受影响；CI 发布的镜像从 `VERSION` 传入，标签不变。`scripts/deploy` 单容器方式的默认镜像改为 `opsflow:<VERSION 里的版本>`（读不到为 `opsflow:dev`），设置了 `OPSFLOW_DOCKER_IMAGE` 的不受影响。回退：把 `ARG` 默认值改回具体版本。
- **新增 `scripts/dev/check-version.sh`**：检查 pom、Dockerfile、compose 默认镜像标签与 `VERSION` 一致，CI 的 lint 会跑；不一致时 CI 失败。只影响开发流程，不影响部署。
- **数据库迁移 V8：默认「通用后端 Dockerfile 模版」和「后端镜像制作」步骤**（升级时自动执行，只改仍是出厂内容的记录）：
  - 问题：以前「后端镜像制作」把整个代码目录当 docker build 上下文，代码仓库自带的 `.dockerignore` 排除了 `target/` 时（OpsFlow 自身就是），会报 `COPY failed: file not found in build context`；默认运行镜像 `eclipse-temurin:8-jre` 也跑不了 JDK 11 及以上编译的 jar。
  - 构建命令改为：先把 `target/app.jar` 拷到 `target/docker-context/`，再以这个目录为上下文执行 `docker build`。不受仓库自带的 Dockerfile、`.dockerignore` 影响，发给 Docker 的上下文只有一个 jar。
  - Dockerfile 模版改为 `COPY app.jar app.jar`；运行时 JRE 改为 `ARG JAVA_VERSION=17` + `FROM eclipse-temurin:${JAVA_VERSION}-jre`，JDK 8～17 编译的 jar 都能运行，需要其他版本改 `JAVA_VERSION` 的默认值。
  - 改过模版 1 内容、或改过步骤 3 构建命令的不会被覆盖；想用新写法的，照默认模版手动改。自己复制出来的模版和步骤也不受影响。新旧两种写法要配套：新模版的 `COPY app.jar` 只能配新构建命令，旧模版的 `COPY target/app.jar` 只能配旧构建命令。
  - 回退：在「模版管理」「步骤管理」里把内容改回旧写法（`FROM eclipse-temurin:8-jre`、`COPY target/app.jar app.jar`、构建命令 `docker build -f ${dockerfilePath} -t ${harbor}/${namespace}/${serviceName}:${tag} ${workspace}`）；回退镜像版本不需要改库，Flyway 不会回滚 V8，留着不影响旧版本运行。
- **添加 / 修改组件时，访问地址的占位示例随类型变化**：Harbor、通用 Registry v2 显示仓库地址示例，其余类型不变。只改界面提示。
- **本地构建节点镜像加装 JDK 17**（`scripts/local/build-nodes`，只影响用这套脚本搭本地构建节点的）：JDK 17 装在 `/opt/java/jdk17`，不进默认 PATH，默认仍是 JDK 8；需要 JDK 17 的项目在构建命令里 `export JAVA_HOME=/opt/java/jdk17`。重新构建节点镜像后生效。
- **文档里的版本号改为占位符**：README、部署文档和 Dockerfile 注释不再写具体版本。快速体验命令用 `latest`，正式环境请固定到具体版本（见 Releases）；需要固定版本的地方写 `<版本>`；从源码构建的命令用 `"$(cat VERSION)"` 取当前源码的版本。只改文档，行为不变。

## 1.1.3（2026-11-27）

没有数据库迁移（仍是 V7），升级只换镜像；回退可以直接换回 1.1.2 镜像，不用改库。

> **升级前必看：通知标题格式变了。** 流水线结果通知（站内信，企业版的飞书卡片同样适用）的标题从「流水线成功 / 失败：…」改为带运行类型和图标的「❌ 发布失败：order → prod」「✅ 构建成功：order → test」这类格式。**按标题关键字过滤或转发通知的规则**（如邮件 / 群机器人规则匹配「流水线失败」）升级后会匹配不上，要改成新标题，或改为匹配「失败：」。细节见下面「流水线结果通知的内容变了」。

- **列表页统一列宽和换行**（社区版和企业版共用）：短字段（编号、名称、环境、状态、标签等）不再从中间折行；描述、审批链等长文本列可以换行；仓库、集群地址、Webhook 等地址类列单行显示、超出省略，完整地址在鼠标悬停提示里；操作列固定在表格右侧，横向滚动时按钮始终可见。服务页的 Git 仓库只显示「组/仓库名」。节点页的「重置主机密钥」和「删除」收进行尾的「更多」菜单。自己改过列表样式的，表头新增的样式类为 `col-wrap`、`col-truncate`、`col-actions`，「更多」菜单的公共函数为 `toggleRowActionMenu` / `rowMoreButtonHtml`。接口没有变化。
- **表头不再折行**：所有列表的表头都单行显示，短列至少和表头文字一样宽（英文界面的 Project name、Service type、Timeout (s) 等以前会折成两行）；只有地址列没有可换行列的表，剩余宽度按内容比例分给各列，不再全部给地址列。新增样式类 `col-grow`，供页面给需要省略的列指定百分比宽度。
- **弹窗支持 Esc 关闭**：用通用弹窗（`showModal`）打开的弹窗现在都能按 Esc 关闭，关闭后焦点回到打开它的按钮；叠在弹窗上的确认框、下拉框按 Esc 只关自己。表单里有改过还没保存的内容时，按 Esc 会先弹「放弃未保存的内容？」确认，选「继续编辑」弹窗不关；没改过或只读弹窗照旧直接关，点 × 和「取消」不确认。两步验证的强制设置弹窗不受影响。`showModal` 新增可选的第 4 个参数 `options.onLocaleChange`：弹窗开着时切换界面语言会调用它，用来按新语言重绘（只读的详情类弹窗用）；不传时和以前一样，已有调用不用改。
- **流水线「通知」步骤**：步骤定义里去掉了一直没有生效的「通知 Webhook」输入框，改为必填的「消息内容」（参数 `message`）；已保存的 Webhook 值忽略即可，不影响执行。以前没填消息内容的通知步骤执行时仍发默认文案「Pipeline执行完成」，但编辑保存时要补上消息内容，否则接口返回 400「消息内容不能为空」（内置的「通知」步骤定义也一样）。步骤编辑器新增通用的内容字段扩展点 `registerStepContentFieldExtension(stepType, field)`；通知扩展 SPI `JobNotifyExtension` 新增带通道 id 的 `sendStepMessage` 默认方法，已有实现不用改。没有数据库迁移。
- **流水线结果通知的内容变了**（站内信，企业版的飞书卡片同样适用）：
  - 标题改为带运行类型和结果图标，例如「❌ 发布失败：order → prod」「✅ 构建成功：order → test」「✅ 回滚成功：…」，判断不了类型时是「✅ 流水线成功：…」（以前是「流水线成功 / 失败：…」）。**按标题关键字过滤或转发通知的规则**（如邮件 / 群机器人规则匹配「流水线失败」）要改成新标题，或改为匹配「失败：」。
  - 正文新增流水线、触发方式、开始时间、失败步骤（「第 3 步 推送镜像」），字段顺序为：项目、服务、环境、流水线、分支/Tag、镜像、任务编号、触发方式、触发人、开始时间、耗时、失败步骤；失败原因仍在最后。「触发方式」只写回滚、上线任务、Webhook（代码推送），手动和重新构建区分不了，不写。
  - 「查看详情」和站内信改为打开这次 Job 的详情页 `/pipeline?job=<Job id>`（以前是首页 / 流水线列表）；未登录打开时登录后回到该页面。已经发出的旧站内信仍跳到流水线列表。
- **「通知」步骤的消息内容支持变量** `${service}` `${env}` `${branch}` `${image}` `${jobNumber}` `${trigger}` `${project}` `${pipeline}`，执行时替换成本次 Job 的值；不认识的变量原样保留。以前消息里本来就写了这几个 `${...}` 字样的，现在会被替换。通知扩展 SPI `PipelineNotifyService` 新增 `renderStepMessage` 默认方法。
- **从链接打开的流水线详情会标出链接里的那次构建**：从站内信、通知「查看详情」（`/pipeline?job=<id>`）或工作台的构建条目打开时，「当前」和高亮落在链接指定的那次构建上，需要时自动翻到它所在的页（以前总是标出运行中或最新的那次）。从流水线列表进入时不变。接口 `stage-view` 新增可选参数 `focus`（构建 id），不传时行为不变；构建历史在同一时间下再按 id 倒序，翻页顺序稳定。
- **「通知」步骤没有指定通道时，步骤日志不再写「指定通道: 未指定，按通道规则匹配」这一行**（社区版没有通道，这行容易误导）；只有确实指定了通道才写。发送行为不变。

## 1.1.2（2026-11-27）

没有数据库迁移（仍是 V7），升级只换镜像；回退可以直接换回 1.1.1 镜像，不用改库。

- **登录页改为左右分栏**：左栏是品牌、标语和流水线示意，配色与登录后的控制台侧栏一致；右栏是语言切换和登录框。窗口宽度小于 860px（手机）时左栏变成顶部横带，登录框不再套卡片。登录流程、两步验证和接口都没有变化。自己改过登录页样式的，原来的 `--login-grad-*` CSS 变量已删除，改用 `--sidebar-top`、`--sidebar-bottom`。
- **本机执行的步骤超时或被取消时，会终止这次命令启动的全部进程**（以前只结束外层的 `sh`，子进程会继续在后台跑完）。已经输出的内容保留在步骤日志里；超时后被放弃的步骤不再往阶段日志里补写「(无输出)」「退出码」之类的收尾行。
- **SSH 步骤超时或被取消时，会终止节点上这次命令启动的全部进程。** 以前只断开 SSH 连接，远程命令会继续跑完。现在会另开一条连接，先发 TERM，约 3 秒后仍未退出的发 KILL。部署脚本里用 `nohup … &` 放到后台的进程也属于这次命令，超时或取消时会一起被终止；正常执行完的命令不受影响。需要在超时后继续运行的后台进程，请改由 systemd 等服务管理器启动。
- 终止依赖节点的 `/proc`（Linux 都有）。没有 `/proc` 的节点无法终止，步骤结果会注明「命令可能仍在运行」，行为与以前相同。
- 超时或取消前已经收到的输出会保留在步骤日志里。
- **社区版界面加了源码入口**（AGPLv3 第 13 条要求让通过网络使用的用户能拿到源码）：登录页登录框下方、登录后侧栏底部显示「OpsFlow 社区版 v<版本> · AGPLv3 · 源码」，「源码」链接到 GitHub 上当前版本的 tag，版本号不是正式版本时链接到仓库首页。免登录的版本接口 `GET /api/system/version` 多返回一个 `edition` 字段（社区版为 `community`），不含其他信息。体验镜像 `opsflow-allinone` 补上了许可证标签 `org.opencontainers.image.licenses=AGPL-3.0-only`（程序镜像已有）。

## 1.1.1（2026-11-26）

没有数据库迁移，升级只换镜像。

- **许可证改为 GNU AGPLv3**（AGPL-3.0-only，原为 MIT）。只对 1.1.1 及以后的版本生效，1.1.0 及更早的版本仍按 MIT。自己或公司内部部署、不修改源码时没有额外义务；修改后分发，或者把修改后的版本通过网络提供给别人使用，要向这些用户提供修改后的完整源码。详见 README「许可证」。
- 登录页的用户名、密码补上了必填星号（只是标记，校验没变）。
- 「新建 Job」去掉了「构建完成后自动部署」勾选框（它此前不生效）。是否部署由所选流水线模版里有没有部署步骤决定。
- 接口 `/api/build/start` 仍接受 `autoDeploy` 字段，但会忽略，已有的调用方不用改。
- 源码目录去掉了 `opsflow-` 前缀：`opsflow-core/` → `core/`，`opsflow-app/` → `app/`。只影响从源码构建的用户：jar 产物从 `opsflow-app/target/opsflow.jar` 变为 `app/target/opsflow.jar`（`scripts/deploy` 和 `scripts/database/migrate.sh` 已同步）；Maven 的 groupId / artifactId、jar 名、镜像名都不变。本地旧的 `opsflow-*/target` 目录可以直接删掉。
- 使用文档两步验证一节补了「脚本调用接口」：开了两步验证后用账号密码调接口的脚本怎么登录，含完整的 curl 示例（登录 → 用 `oathtool` 算动态码提交 `/api/auth/two-factor/verify` → 用同一个 Cookie 调接口）。要点：
  - 策略为「用户自愿开启」时，给脚本单独建一个不绑定两步验证的账号即可，脚本不用改。
  - 策略为「全员强制」时，脚本账号也必须绑定，脚本要保存验证器密钥并自己算动态码；密钥和密码放在一起，这个账号的两步验证就只剩一道防线，要给它最小权限并限制密钥的读取权限。
  - 接口本身没有变化。以后计划提供 API Token，届时脚本可以不再用密码和动态码。

## 1.1.0（2026-11-26）

这一版有三项变化：后端接口按页面星号校验必填项；新增两步验证和「安全设置」菜单；「配置」菜单改名为「系统设置」并调整了页面。从 1.0.0 之前的版本升级时，还要看下面的 1.0.0 段落。

升级要注意：

- **先备份**：备份数据库和 `./data` 目录。`./data` 里有凭据加密主密钥 `secret.key`，钥匙串和两步验证的密钥都靠它解密。
- **数据库迁移到 V7**：启动时自动执行，只新建三张两步验证相关的表，不改已有数据。关闭了自动迁移（`OPSFLOW_DB_MIGRATE=false`）的环境，升级前先执行 `scripts/database/migrate.sh`。
- **直接调接口的脚本要逐个核对**：带星号的字段传空值（`null`、空串、纯空白）现在返回 HTTP 400「X不能为空」，以前能存进去的空名称、空密码、空配置会被拒绝。按下面「接口必填项校验」的清单逐个接口核对。只用页面操作不受影响。
- **缺密码、密钥的旧记录**：节点、钥匙串编辑时要先补上才能保存。导入过示例数据的环境有 3 个节点、6 个钥匙串属于这种情况。
- **两步验证默认关闭**，升级后登录行为不变；菜单改名后旧地址自动跳转。
- **回退**：可以不改库直接换回旧版镜像，库里多出来的 V7 会被忽略。回退期间两步验证不起作用。

### 接口必填项校验

**结论：页面上带星号的字段，后端新建和修改接口现在都会校验，空值返回 HTTP 400「X不能为空」。** 只用页面操作不受影响（前端本来就拦）；直接调接口的脚本，如果以前靠后端「不校验」存进空值，升级后会失败。没有数据库迁移，不改已有数据。

#### 规则

- **空值**指 `null`、空串 `""` 和纯空白（如 `" "`），三者同等对待。
- **原来有默认值的字段**：新建时不传，仍用默认值；只有显式传空串或纯空白才拒绝。涉及服务类型 `serviceType`（默认 `backend`）、环境类型 `envType`（按名称推断）、步骤定义超时 `timeoutSeconds`（默认 60）。
- **部分更新的修改接口**（服务、集群、组件、节点、用户、角色、权限、流水线）：请求里**不带**的字段保持原值，**带了空值**才拒绝。
- **整体提交的修改接口**（环境、钥匙串、步骤定义、模版、流水线任务修改）：必填字段缺了就拒绝，和以前一样。
- **密码、私钥、密钥**：修改时留空或传掩码 `******` 表示不修改，旧值照常算数。条件必填（如「password 认证必须有密码」）按**合并旧值后**的结果校验。
- 普通文本字段保存去掉首尾空白后的值；密码、私钥、Token、API Key、Client Secret 和步骤内容项原样保存，不去空白。

#### 以前能成功、现在会被拒绝的请求

按接口分组。没列出的字段和接口行为不变。

**服务** `POST /api/service/create`、`PUT /api/service/{id}`

- 新建不带 `name`，或 `name` 为空 → 「服务名称不能为空」。
- 新建时 `componentId` 和 `gitRepo` 都没有 → 「请选择 Git 组件」。直接传完整 `gitRepo` 的老用法仍然可以。
- 显式传空的 `serviceType`（新建、修改都算）→ 「服务类型不能为空」。不带仍默认 `backend`。
- 修改时把 `name` 传成空值 → 拒绝。

**集群** `POST /api/cluster/create`、`PUT /api/cluster/{id}`

- 修改时把 `name` 传成空值 → 「集群名称不能为空」（以前修改不校验，会存成空名）。

**环境** `POST /api/env/create`、`PUT /api/env/{id}`

- 显式传空的 `envType`（新建、修改都算）→ 「环境类型不能为空」。新建不带仍按名称推断。

**钥匙串** `/api/credential`

按类型，配置里必须有这些项（以前都不校验）：

| 类型 | 必填配置项 |
|---|---|
| `username_password`、`ssh_password` | `username`、`password` |
| `token` | `token` |
| `api_key` | `apiKey` |
| `oauth` | `clientId`、`clientSecret` |
| `ssh_key` | `username`、`privateKey` |
| `kubeconfig` | 不强制 |

修改时只改类型、不带配置，会用库里的旧配置校验。只改名称或描述、不带 `configData` 不受影响。

**组件** `POST /api/component/create`、`PUT /api/component/{id}`

- 修改时把 `name`、`type`、`url` 传成空值 → 拒绝（以前修改不校验）。
- 没选钥匙串、手填认证时，按 `authType` 必须填对应项：`api_key` → `apiKey`；`username_password` → `username`、`password`；`token` → `token`；`oauth` → `clientId`、`clientSecret`。

**节点** `POST /api/node/create`、`PUT /api/node/{id}`

- 新建必须带 `nodeType`、`host`、`authType`、`username`（以前新建只校验名称）。
- `password` 认证要有密码，`private_key` 认证要有私钥（合并旧值后判断）。
- 修改时把上面这些字段传成空值 → 拒绝。

**用户** `POST /api/user/create`、`PUT /api/user/{id}`

- 新建不带 `username` → 「用户名不能为空」；用户名去空白后再查重。
- 新建时密码为纯空白 → 拒绝（以前空串拒绝，纯空白能存）。
- 修改时把 `username` 传成空值 → 拒绝。

**角色** `/api/role`

- 修改时把名称、代码传成空值 → 「角色名称不能为空」「角色代码不能为空」（以前修改不校验）。

**权限** `/api/permission`

- 新建必须带名称、代码；修改时传空值 → 拒绝（以前都不校验）。

**流水线** `POST /api/pipeline/create`、`PUT /api/pipeline/{id}`

- 新建不带 `name` → 「流水线名称不能为空」；修改时传空值 → 拒绝。
- `steps` 里某一步 `stepTemplateId` 和 `stepType` 都没有 → 「第 N 个步骤未选择步骤定义」。内联 `stepType` 的老用法仍然可以。

**步骤定义** `/api/pipeline-step-def`

按类型必须有内容项（以前不校验）：

| 类型 | 必填内容项 |
|---|---|
| `build` | `buildCommand` |
| `docker_build` | `dockerfileTemplateId`、`dockerBuildCommand` |
| `push_image` | `dockerPushCommand` |
| `render_template` | `deploymentTemplateId` |

`timeoutSeconds` 不带仍默认 60；传 0 或负数仍报「超时时间不能小于1秒」，和以前一样。

**模版** `/api/pipeline-template`

- 修改时按**库里**的模版类型校验必填项（以前按请求里的类型），见下面「顺带修复」。

#### 升级后要处理的旧数据

条件必填按合并旧值后的结果校验，所以**库里本来就缺密码或密钥的记录，编辑时要先补上才能保存**：

- 导入过示例数据（`scripts/database/sample/sample-data.sql`）的环境：3 个节点的密码为空，编辑节点时要填密码；6 个钥匙串的配置为空，修改时如果带了配置（`configData`），要把该类型的必填项补全。只改名称、描述不受影响。
- 自己的库里如果有类似记录（通过接口存进了空密码、空配置），处理方式相同。

#### 不受影响的接口

- `POST /api/build/start` 的 `branch` **不强制**：拉代码步骤可以在步骤参数里写死分支，流水线也可以没有拉代码步骤，所以不带分支仍是合法用法。带了会存去空白后的值，纯空白按没带处理。注意运行时**不会**自动用服务的默认分支。
- `PUT /api/pipeline-run/{jobId}` 的分支仍然必填，和以前一样。
- 项目、流水线视图、修改密码（`/api/auth/change-password`）的校验不变。

#### 顺带修复的问题

| 问题 | 以前 | 现在 |
|---|---|---|
| 节点修改不带 `host` | 被误判为「换了机器」，清掉已保存的主机指纹 | 不带 `host` 保持原值，指纹保留 |
| 环境修改不带 `envType` | 按名称重新推断，名称不是 `prod` 的生产环境会被改成非生产 | 不带 `envType` 保持原值 |
| 部分更新接口的返回值 | 请求里没带名称时，返回值里名称为 `null` | 返回库里的实际名称 |
| 模版修改的校验 | 按请求里的类型校验必填项 | 按库里的类型校验 |
| 用户修改密码传纯空白 | 把空白存成新密码 | 视为不修改 |

### 安全设置与两步验证

新增两步验证（TOTP 动态码 + 恢复码）。**默认关闭，升级后登录行为不变**，管理员开启后才生效。

#### 新功能

- 「系统设置」下新增「安全设置」菜单，地址 `/security`，需要 `system:config`。页签「两步验证」里选策略：
  - **关闭**（默认）：登录只需密码。已绑定的验证器保留，重新开启后继续可用；
  - **用户自愿开启**：用户在右上角用户菜单「两步验证」里自行绑定，绑定后登录要输动态码；
  - **全员强制**：所有可用账号登录都要输动态码，还没绑定的用户登录后先被引导去绑定，绑定完成前其他功能都用不了。
- 只对**账号密码登录和 LDAP 登录**生效。
- 绑定时用手机验证器 App 扫二维码（也可以手动输入密钥），再输一次动态码确认，然后生成 10 个恢复码。恢复码每个只能用一次，只在生成时显示一次。
- 已绑定的用户可以重新生成恢复码、更换验证器、解除绑定；这些操作都要先输当前动态码或一个恢复码。全员强制时不能解除绑定，只能更换验证器。
- 登录第二步：动态码或恢复码输错 5 次，要回到第一步重新输密码；第一步通过后 5 分钟内没完成第二步也要重新登录。同一个动态码只能用一次。
- 「用户管理」列表多了「两步验证」状态列，有 `user:manage` 的管理员可以重置他人的绑定（重置后该用户的验证器和恢复码全部作废）。策略为关闭时这一列和重置按钮不显示。

#### 数据库

迁移 V7 新建三张表，**只建表，不改已有数据**：

| 表 | 用途 |
|---|---|
| `user_two_factor` | 每个用户的验证器密钥（用凭据主密钥加密存库）、绑定时间、防重放用的最后时间窗 |
| `user_recovery_code` | 恢复码，只存哈希 |
| `user_external_identity` | 外部登录账号和本地用户的对应关系（社区版不使用，为空表） |

策略存在系统配置里（`config_type = security`，`config_key = twoFactorPolicy`，取值 `off` / `optional` / `required`），没有单独的表，也没有新权限码。

启动时会自动执行迁移；关闭了自动迁移（`OPSFLOW_DB_MIGRATE=false`）的环境，升级前先执行 `scripts/database/migrate.sh`。

#### 开启「全员强制」前

- **管理员自己先绑定**：先切到「用户自愿开启」，管理员绑定并试一次用动态码登录，再切到「全员强制」。保存「全员强制」时会提示还有多少人没绑定。
- **服务器时间要准**：动态码按服务器时间校验，允许前后 30 秒误差。服务器和手机时间差得多时所有人都会提示动态码不正确，请确认服务器开了时间同步（NTP / chrony）。
- **恢复码要保存好**：手机丢了或换机时，用恢复码登录，然后在「两步验证」里更换验证器。
- **管理员可以兜底**：用户丢了手机又没有恢复码时，有 `user:manage` 的管理员在「用户管理」里重置他的绑定；全员强制下该用户下次登录会被引导重新绑定。
- **凭据主密钥要备份**：验证器密钥用凭据主密钥（`./data/secret.key` 或 `OPSFLOW_SECRET_KEY`，见 [config/README.md](../config/README.md#凭据加密主密钥)）加密。主密钥丢失或被换掉后，已绑定用户的动态码都会校验失败，只能用恢复码登录后更换验证器，或由管理员重置。

#### 审计

两步验证相关的操作都会记审计（如「两步验证登录」「确认绑定两步验证」「重置两步验证」），但**动态码和恢复码不会被记录**，请求摘要里显示为 `******`。

#### 接口变化

新接口：

| 接口 | 说明 |
|---|---|
| `GET /api/auth/two-factor/status` | 当前用户的两步验证状态 |
| `POST /api/auth/two-factor/enroll/start`、`/enroll/confirm` | 开始绑定、输入动态码确认绑定（返回恢复码） |
| `POST /api/auth/two-factor/recovery-codes/regenerate`、`/replace`、`/disable` | 重新生成恢复码、更换验证器、解除绑定，都要带 `code` 或 `recoveryCode` |
| `POST /api/auth/two-factor/verify` | 登录第二步，不需要登录态 |
| `GET /api/security/two-factor/summary` | 策略和绑定人数，需要 `system:config` |
| `POST /api/user/{id}/two-factor/reset` | 重置某个用户的绑定，需要 `user:manage` |

已有接口的变化：

- `POST /api/auth/login`：用户需要输动态码时不再直接登录成功，而是返回 `{"success": false, "step": "two_factor", ...}`，要再调 `/api/auth/two-factor/verify`。**用账号密码调接口的脚本**，在开启两步验证且该账号已绑定后会登录不了，策略为「用户自愿开启」时，可以给脚本单独建一个不绑定两步验证的账号；策略为「全员强制」时，脚本账号也必须走第二步。脚本怎么走第二步见[使用文档「脚本调用接口」](USAGE.md#82-两步验证系统设置--安全设置)。
- `GET /api/auth/user` 多了 `twoFactor` 字段；用户列表和详情多了 `twoFactorEnabled`。
- 全员强制下还没绑定的用户，访问 `/api/auth/` 以外的接口返回 403，`code` 为 `two_factor.must_enroll`。
- `/api/system/config` 保存 `security.twoFactorPolicy` 时只接受 `off` / `optional` / `required`。

#### 回退到旧版

- **可以不改库直接换回旧版**，旧版能正常启动（库里多出来的 V7 会被旧版忽略）。
- 回退期间两步验证不起作用：**已绑定的用户只凭密码就能登录**。再升级回来后，绑定和策略都还在。
- 如果要把数据库也彻底回退，需要删掉 V7 的三张表和迁移记录。删除前先备份这三张表：删掉后所有用户的绑定和恢复码都不可恢复，再升级时要重新绑定。

### 系统设置菜单调整

只调整了菜单和页面，**数据库没有变化**（没有新迁移、没有新权限码），后端接口和接口鉴权都不变。

#### 菜单和页面改名

| 原来 | 现在 | 页面地址 |
|---|---|---|
| 侧栏分组「配置」（Settings） | 「系统设置」（System settings） | — |
| 「凭据与组件」（Credentials） | 「凭据与集成」（Credentials & Integrations） | `/credentials`，不变 |
| 页签「钥匙串管理」「组件管理」 | 「钥匙串」「组件」 | `/credentials#keychain`、`/credentials#component` |
| 「LDAP 登录」（LDAP Login） | 「登录方式」（Sign-in Methods），LDAP 是其中第一个页签 | `/authentication`（原 `/ldap`） |

「系统设置」分组的顺序：流水线配置 → 凭据与集成 → 登录方式 → 安全设置（「安全设置」见上面的两步验证）。

#### 旧地址和书签

旧书签照样能用：

- `/ldap` 跳转到 `/authentication`；
- `/credentials` 地址没变。

页面支持 `/<路径>#<页签>` 直接打开某个页签，如 `/credentials#component`、`/authentication#ldap`。页签不存在或当前用户看不到时，打开该页面的默认页签；默认页签也看不到时，打开第一个可见页签。

#### 菜单可见性

- 社区版行为不变：「凭据与集成」需要 `credential:manage`，「登录方式」需要 `system:config`。
- 「凭据与集成」菜单改为看页面里有没有可见的页签：有任意一个可见页签就显示菜单，一个都没有就隐藏，直接打开地址也会被拦回。
- 后端接口的权限校验没有变，菜单显示不代表能调用对应接口。

#### 需要做什么

无需处理。使用文档、截图或内部培训材料里写着旧菜单名的，按上表更新即可。

### 企业版

企业版另有对应变化，见企业版升级说明。

## 1.0.0（社区版，Open Core 拆分后的第一个版本）

1.0.0 之前的版本在同一个包里带着企业功能的代码。从 1.0.0 起，社区版只包含核心 CI/CD，企业功能由企业版单独提供（<https://www.opslink.cn>）。库结构不变，升级不丢数据。

### 必看

| 变化 | 影响 | 需要做什么 |
|---|---|---|
| 新增权限 `pipeline:run:prod`「部署生产环境」（迁移 V6） | 普通流水线构建、重建、编辑生产环境的任务，开启推送构建，都需要这个权限。迁移**不会**把它分给任何角色：管理员（`*`）自动拥有，其他人升级后会被拒，提示「部署生产环境需要「部署生产环境」权限（pipeline:run:prod）」，构建页也看不到生产环境 | 升级后在「角色管理」里给需要发布生产的角色加上这个权限 |
| 生产发布不再强制走「上线任务」 | 旧版本开着「上线任务与审批」时，生产只能通过上线任务发布；社区版没有上线任务，有 `pipeline:run:prod` 权限的人可以直接构建部署生产 | 需要审批流程的团队，用企业版 |
| 企业功能的接口在社区版返回 404 | 上线任务和审批（`/api/task/*`、`/api/approval/*`）、操作审计、通知集成、企业品牌、License、飞书登录 | 这些功能的数据保留在库里，没有删除；改用企业版后原样可用 |

### 接口字段变化

| 接口 | 变化 |
|---|---|
| `GET /api/user/list`、`GET /api/user/{id}` | 不再返回顶层 `feishuUserId`（飞书属于企业版）。新增 `extra` 对象放扩展字段，社区版为空 |
| `POST /api/user/create`、`PUT /api/user/{id}` | 请求体里的 `feishuUserId` 在社区版会被忽略 |
| `GET /api/edition` | 新接口：返回当前版本（`community`）和已开通的功能 |

### 其他

- 没有配置构建节点或部署节点时，流水线命令在 OpsFlow 所在的机器上**本地执行**（与旧版一致），见 [USAGE.md §3.3](USAGE.md#33-节点管理)。
