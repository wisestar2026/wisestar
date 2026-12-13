# research-platform AGENTS.md

本文件面向在此目录工作的 AI/自动化编码代理。改动前先读根目录 `AGENTS.md` 与 `.monkeycode/specs/2026-11-23-teaching-research-platform-v2/` 下的需求与设计。

## 定位

教研平台是独立部署的 Web 系统，与 AI 自习室（`server/` + `wisestar-client/`）代码、进程、数据库分离。两套系统只通过只读接口通信：

- 本系统调用 AI 自习室：`OPEN_RESEARCH_BASE_URL` + `X-Research-Token`
- 契约唯一真源：`contract/open-research-v1.yaml`
- 禁止跨库 JOIN、直连对方数据库、反向写入

## 技术栈与端口

- 后端：Spring Boot 2.7.7 / JDK 17 / MyBatis-Plus 3.5.0 / H2（预览）或 MySQL 8（生产），包名 `cn.wisestar.research`，端口 7010，context-path `/api`
- 前端：React 19 / antd 6 / Vite 5 / zustand，端口 3100，开发时 `/api` 反代到 7010；**推荐从主站 3000 的 `/research/` 进入**（3000 反代 3100 与 `/research/api`→7010），`client/.env.development`（已提交）固定 `VITE_BASE_PATH=/research/`、`VITE_API_BASE=/research/api`，本地可用 `.env.local`（gitignore）覆盖，与生产 nginx 一致
- 生产路径：`VITE_BASE_PATH=/research/`、API `/research/api`、Cookie `research-token` 且 `Path=/research`

## 构建与启动

```bash
cd research-platform/server
mvn clean package -DskipTests
./start-preview.sh

cd research-platform/client
npm install
npm run dev
npm run lint
npm run build
```

AI 自习室一侧的改动仍需按其根目录 `AGENTS.md` 构建：`cd server && mvn clean package -pl api -am -DskipTests`。

### 数据快照与恢复

```bash
# 停止教研后端后导出（H2 全量 + MySQL data-only）
cd research-platform/server
./db-export.sh
./db-export-mysql.sh

# 新环境启动：data/wisestar_research.mv.db 缺失时自动从快照恢复
./start-preview.sh
```

- H2 快照 `db-snapshot/wisestar_research.sql`、MySQL 数据包 `db-snapshot/wisestar-research-mysql.sql.gz` 均入库。
- H2 运行库 `data/wisestar_research.mv.db` 被 gitignore；H2 单进程独占，导出前必须停后端，禁止 `AUTO_SERVER`。
- 会话收尾时必须重导快照并提交，否则新环境只能拿到种子数据。

## 目录职责

- `server/src/main/java/cn/wisestar/research/common`：统一响应 `R`、分页、异常、审计字段与自动填充、MyBatis-Plus 配置
- `auth`：本地管理员、JWT、鉴权过滤器、远端账号校验
- `plan`：班课方案实体、服务、接口、DTO
- `lesson`：课次实体、状态流转、AI 自习室章节/知识点关联、服务、接口、DTO（单方案最多 20 节）
- `card`：知识点卡片实体、完成度计算、排序、服务、接口、DTO
- `exam`：真题试卷与逐题录入、草稿→待审核→已归档流转、绑定方案、服务、接口、DTO
- `analysis`：基于已归档真题的知识点/题型/重点题统计与课次匹配（只读）
- `paper`：组卷试卷与题目快照、学生卷/教师卷预览、打印 HTML、模板保存与复用，服务、接口、DTO
- `remote`：AI 自习室只读客户端（教材树 + 远端题库检索），统一超时、服务令牌、短缓存与 503 降级，服务、接口、DTO
- `resource`：外部资源导航（名称/链接/学科/年级/分类/简介/知识点引用）与课次资源关联，服务、接口、DTO
- `export`：按方案与课次生成教师版/家长版 HTML 文档、导出记录与下载，服务、接口、DTO
- `dashboard`：教学仪表盘只读聚合（`GET /dashboard/overview`，学科 → 课程/班课方案 → 课次），数据范围跟随方案的创建人权限
- `flow`：流程日志（创建/修改/提交/审核/撤回/删除）
- `system`：健康检查
- `server/src/main/resources/db`：H2 与 MySQL 两份幂等脚本，必须同步修改
- `client/src/api`：所有 HTTP 调用统一走 `request.js`（已解包统一响应）

## 业务约定

- 角色三级：`ADMIN`（全部数据）、`SUPERVISOR`（全部数据 + 审核）、`TEACHER`（仅本人创建的数据）
- 方案状态：`DRAFT → PENDING → APPROVED / REJECTED`；撤回 `APPROVED → DRAFT`
- 课次状态：`DRAFT → PENDING → FINAL`，撤回/驳回回 `DRAFT`；单方案最多 20 节，超出拒绝新增；数据权限跟随所属方案（老师仅本人方案）
- 课次关联 AI 自习室知识点：课次可多选章节下的知识点，保存时快照 `chapter/section/knowledge_point` 的 id 与名称到 `t_research_lesson_knowledge`，主站仍为唯一真源；编辑页按方案学科/年级加载远端章节（册别按 `上/上册`、`下/下册` 前缀过滤），支持直接带知识点进入远端题库组卷
- 知识点卡片：名称、时长、学情预判、学习目标、题型清单、授课策略均非空才 `completed`；课次 `PENDING` 时禁止增删改；卡片/课次信息变更使已定稿课次回流 `DRAFT` 并记 `REOPEN`
- 组卷选题三来源：已归档真题（`EXAM`）、远端只读题库（`REMOTE`，经 `RemoteResearchClient` 代理 `/open/research/v1/questions`）、手动临时题（`TEMP`）；远端不可用时接口返回 503，前端提示后本地组卷继续可用
- 真题状态：`DRAFT → PENDING → ARCHIVED`，驳回回 `DRAFT` 并写 `reject_reason`；只有草稿可改题目，只有已归档进入分析库；题目 `kp_refs` 存 `[{id,name}]` JSON，只保留远端引用与展示名
- 考点分析（`/analysis/*`）只统计 `ARCHIVED` 真题；知识点占比 = 该知识点累计分值 / 范围内全部题目分值；`lesson-matches` 按知识点名称与课次/卡片文本做名称匹配，仅作推荐，绑定仍人工确认
- 组卷无审核，老师保存即定稿；题目正文/答案/解析在加入试卷时写入 `question_snapshot`，后续源题修改不影响历史试卷；排序、分值、题干修改只作用于当前试卷
- 试题来源 `t_research_paper_question.source_type`：`EXAM`（真题引用）、`REMOTE`（远端题库引用）与 `TEMP`（手动补题）；同一试卷内按 `source_id` 判重
- 模板是 `is_template=1` 的独立试卷行，保存模板复制当前题目快照与分值；`POST /papers/from-template/{id}` 再复制一份新试卷，模板本身不被改动
- 试卷/模板数据权限：老师仅本人创建，主管与管理员可查看全部
- PDF 导出走浏览器打印（预览弹窗 + `window.print`），后端 `GET /papers/{id}/print?view=` 额外提供 A4 打印友好 HTML，不引入额外 PDF 组件
- 资源导航（`/resources`）无审核、全登录用户可见；`url` 必须 `http://` 或 `https://`；课次通过 `t_research_lesson_resource` 多对多引用资源，保存课次时整体替换并保持顺序，删除资源会同步移除课次引用
- 文档导出（`/exports/teacher`、`/exports/parent`）按方案 + 课次同步生成 HTML，文件写入 `research.export.dir`（默认 `./data/exports`），记录状态 `RUNNING/SUCCESS/FAILED`；教师版含全部卡片字段，家长版只含课程基本信息、学习目标、核心知识点、题型与课后安排，不含题目/答案/授课策略，文档内不含页眉页脚与机构水印，且不调用 AI 生成
- 同一 `semester + subject + grade + classType` 只允许一个已发布方案：发布时写 `published_key='1'`，其余为 NULL，靠唯一索引兜底
- 学员账号不能登录教研平台；远端服务不可用时仅本地管理员可登录
- 审核通过/驳回必须写 `t_research_flow_log`，不要绕过 `FlowLogService`
- 前端主布局为左侧菜单栏（`MainLayout` 的 `Sider`），默认首页是 `/dashboard`；仪表盘一次请求 `GET /dashboard/overview` 返回学科/课程/课次计数与课次 `totalGoal`/`boardOutline` 概览，点击课程用抽屉展示课次安排，只读、不写任何表
- 审计列统一 `create_at/create_by/update_at/update_by/is_deleted`，实体继承 `BaseEntity`，不手写时间与操作人

## 部署

- nginx 示例：`deploy/nginx.example.conf`（单域名路径反代）
- 配置全部走环境变量：`DB_URL/DB_USER/DB_PASSWORD`、`OPEN_RESEARCH_BASE_URL`、`RESEARCH_OPEN_TOKEN`、`RESEARCH_JWT_SECRET`、`SERVER_PORT`、`RESEARCH_COOKIE_PATH`
- 生产首次部署：`mysql < server/src/main/resources/db/init-mysql.sql`，然后用 `application-mysql.yml` 启动
- 附件与导出文件以后统一落 `server/data`，单独挂载备份

## 常见坑

- 本系统后端源码按 JDK 17 编译；AI 自习室 `api` 模块仍按 1.8 编译，不要把 record / switch 表达式写进 `server/api`
- MyBatis-Plus Mapper 接口必须显式加 `@Mapper`（本系统未在启动类做 `@MapperScan`），否则启动报 `NoSuchBeanDefinitionException`
- 前端使用 antd 6，`Space` 用 `orientation="vertical"`（`direction` 已废弃）
- `R` 统一响应在 AI 侧由 `CustomResponseBodyAdvice` 自动包装，本系统由 Controller 显式返回 `R`
- JWT 密钥至少 32 字符，生产必须覆盖默认值
- 前端直接访问 `/login` 需要 nginx 的 SPA 兜底，否则刷新 404
- 1991/7010 只在内网监听，`/open/research/**` 不走 nginx；上线前用安全组确认公网访问不到 1991
- 远端只读客户端构造 URL 时不要先 `builder.build().encode()` 再交给 `RestTemplate.exchange(String)`，中文查询条件会被二次编码导致筛选为空；直接传未编码的 `toUriString()`，由 RestTemplate 统一编码
- 主站 `TemplateQuery.unscoped=true` 只给 `/open/research/v1/questions` 使用，用于跳过创建人/共享范围过滤；普通管理端不要设置
