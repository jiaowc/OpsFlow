-- 通用后端镜像：不再受代码仓库自带的 .dockerignore 影响，默认运行时改为 JRE 17。
-- 以前「后端镜像制作」把整个工作目录当 docker build 上下文，仓库里的 .dockerignore 若排除了 target/（如 OpsFlow 自身），
-- COPY target/app.jar 就会报「file not found in build context」；默认 JRE 8 也跑不了 JDK 11+ 编译的 jar。
-- 现在构建命令先把 target/app.jar 拷到 target/docker-context/ 再以它为上下文构建，Dockerfile 改为 COPY app.jar，
-- 运行时用 ARG JAVA_VERSION（默认 17）。
-- 只更新仍是出厂内容的记录：用户改过的模版 / 步骤（内容或构建命令不同）不覆盖，重复执行也不会再改。

UPDATE `pipeline_template`
SET `content` = '# 通用后端（Java）运行镜像：只打包「后端构建」步骤规范产出的 target/app.jar（单模块/多模块均可）\n# 「后端镜像制作」步骤把 app.jar 单独放进一个临时构建目录再 docker build，\n# 所以不受代码仓库自带的 Dockerfile、.dockerignore（如排除 target/）影响，也不会把整个仓库发给 Docker\n# 运行时 JRE 默认 17：JDK 8～17 编译的 jar 都能运行；需要其他版本改下面的默认值（如 11 / 21）\nARG JAVA_VERSION=17\nFROM eclipse-temurin:${JAVA_VERSION}-jre\n\nWORKDIR /app\n\n# JAVA_OPTS 可在 Deployment 的 env 里整体覆盖；堆大小按容器内存限制的百分比自动计算\nENV TZ=Asia/Shanghai \\\n    LANG=C.UTF-8 \\\n    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError -Dfile.encoding=UTF-8 -Djava.security.egd=file:/dev/./urandom"\n\nCOPY app.jar app.jar\n\n# 可选：以非 root 运行（应用写日志/上传文件的目录需提前创建并授权）\n# RUN useradd -r -u 1000 -m app && chown -R app:app /app\n# USER app\n\nEXPOSE ${servicePort}\n\n# exec 让 java 成为 1 号进程，能收到 K8s 的 SIGTERM 优雅停机；Deployment 的 args 会作为程序参数追加\nENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar \\"$@\\"", "--"]\n',
    `description` = '通用 Java 运行镜像：只打包「后端构建」产出的 target/app.jar，不受仓库自带 Dockerfile / .dockerignore 影响；默认 JRE 17（JDK 8～17 编译的 jar 都能跑），换版本改 JAVA_VERSION；JAVA_OPTS 可由 Deployment 覆盖，支持优雅停机和启动参数',
    `base_image` = 'eclipse-temurin:17-jre',
    `update_time` = NOW()
WHERE `id` = 1
  AND `type` = 'dockerfile'
  AND `content` = '# 通用后端（Java）运行镜像：构建产物约定为 target/app.jar（单模块/多模块均可，由「后端构建」步骤规范产出）\n# 换 JDK 版本只改 FROM：eclipse-temurin:11-jre / 17-jre / 21-jre\nFROM eclipse-temurin:8-jre\n\nWORKDIR /app\n\n# JAVA_OPTS 可在 Deployment 的 env 里整体覆盖；堆大小按容器内存限制的百分比自动计算\nENV TZ=Asia/Shanghai \\\n    LANG=C.UTF-8 \\\n    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError -Dfile.encoding=UTF-8 -Djava.security.egd=file:/dev/./urandom"\n\nCOPY target/app.jar app.jar\n\n# 可选：以非 root 运行（应用写日志/上传文件的目录需提前创建并授权）\n# RUN useradd -r -u 1000 -m app && chown -R app:app /app\n# USER app\n\nEXPOSE ${servicePort}\n\n# exec 让 java 成为 1 号进程，能收到 K8s 的 SIGTERM 优雅停机；Deployment 的 args 会作为程序参数追加\nENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar \\"$@\\"", "--"]\n';

UPDATE `pipeline_step_def`
SET `content_config` = JSON_SET(`content_config`,
        '$.dockerBuildCommand', 'set -e; ctx=${workspace}/target/docker-context; rm -rf "$ctx"; mkdir -p "$ctx"; cp ${workspace}/target/app.jar "$ctx/app.jar"; docker build -f ${dockerfilePath} -t ${harbor}/${namespace}/${serviceName}:${tag} "$ctx"',
        '$.dockerfileContent', '# 通用后端（Java）运行镜像：只打包「后端构建」步骤规范产出的 target/app.jar（单模块/多模块均可）\n# 「后端镜像制作」步骤把 app.jar 单独放进一个临时构建目录再 docker build，\n# 所以不受代码仓库自带的 Dockerfile、.dockerignore（如排除 target/）影响，也不会把整个仓库发给 Docker\n# 运行时 JRE 默认 17：JDK 8～17 编译的 jar 都能运行；需要其他版本改下面的默认值（如 11 / 21）\nARG JAVA_VERSION=17\nFROM eclipse-temurin:${JAVA_VERSION}-jre\n\nWORKDIR /app\n\n# JAVA_OPTS 可在 Deployment 的 env 里整体覆盖；堆大小按容器内存限制的百分比自动计算\nENV TZ=Asia/Shanghai \\\n    LANG=C.UTF-8 \\\n    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError -Dfile.encoding=UTF-8 -Djava.security.egd=file:/dev/./urandom"\n\nCOPY app.jar app.jar\n\n# 可选：以非 root 运行（应用写日志/上传文件的目录需提前创建并授权）\n# RUN useradd -r -u 1000 -m app && chown -R app:app /app\n# USER app\n\nEXPOSE ${servicePort}\n\n# exec 让 java 成为 1 号进程，能收到 K8s 的 SIGTERM 优雅停机；Deployment 的 args 会作为程序参数追加\nENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar \\"$@\\"", "--"]\n'),
    `description` = '通用 Java 镜像构建（只打包 target/app.jar，不受仓库 .dockerignore 影响）',
    `update_time` = NOW()
WHERE `id` = 3
  AND `step_type` = 'docker_build'
  AND JSON_VALID(`content_config`)
  AND JSON_UNQUOTE(JSON_EXTRACT(`content_config`, '$.dockerfileTemplateId')) = '1'
  AND JSON_UNQUOTE(JSON_EXTRACT(`content_config`, '$.dockerBuildCommand')) = 'docker build -f ${dockerfilePath} -t ${harbor}/${namespace}/${serviceName}:${tag} ${workspace}';
