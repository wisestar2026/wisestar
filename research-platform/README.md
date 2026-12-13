# 智慧星教研平台

独立部署的教研工作台，覆盖班课方案、课次备课、真题组卷、资源导航与文档导出。与智慧星 AI 自习室共用账号体系与只读题库接口，代码、进程、数据库完全独立。

## 快速开始

```bash
# 后端（H2 文件库，首次启动自动建表）
cd research-platform/server
mvn clean package -DskipTests
./start-preview.sh

# 前端
cd research-platform/client
npm install
npm run dev
```

- **推荐入口（单端口）**：http://localhost:3000/research/ —— 由主站 `wisestar-client`（3000）反代，`/research/api` 同时转发到本服务 7010，与生产 nginx 路径一致。
- 直连调试：前端 http://localhost:3100/research/、后端 http://localhost:7010/api/health（仅供排障，不要当入口）
- 内置管理员：`admin / 123456`（远端服务不可用时也能登录）
- 老师账号：与 AI 自习室同一套账号密码，角色由远端返回的 `admin/principal/teacher/consultant` 映射

## 当前进度

需求 R1~R18 与四个交付阶段已全部落地，阶段五增强（远端只读教材树、远端题库组卷、知识图谱只读）也已上线。两套系统的完整进度对照见 `docs/项目进度总览.md`。

### 已完成

- 独立工程、独立数据库、统一响应/异常/分页/审计
- 登录：本地管理员 + 远端只读校验 + JWT + 三级角色数据范围
- 班课方案：新建、编辑、删除、提交审核、审核发布/驳回、撤回、流程日志
- 课次备课：课次状态流转与排序、知识点卡片、完成度校验、AI 自习室章节/知识点关联与按知识点组卷
- 真题库：逐题录入、提交审核、归档/驳回、绑定方案
- 考点分析：知识点/题型/重点题统计、课次匹配推荐
- 组卷中心：真题选题 + 远端题库检索 + 手动补题、排序与分值、学生卷/教师卷预览、浏览器打印、模板保存与复用
- 资源导航：外部资源分类维护、课次关联引用
- 文档导出：按方案/课次生成教师版与家长版 HTML，家长版自动隐藏题目、答案与授课策略
- 同一学期 + 学科 + 年级 + 班级类型只允许一个已发布方案
- 远端只读：教材树（章节/小节/知识点）与题库检索/详情，统一超时、短缓存，远端不可用时本地业务继续可用
- 预览数据持久化：H2 全量快照 + MySQL data-only 快照，新环境启动自动恢复

### 未完成 / 待完善

- 服务端 PDF 文件导出（当前为浏览器打印 + A4 HTML）
- 原卷附件文件上传（当前只保存 `pdfUrl` 外链）
- 生产 MySQL 实机回归与性能压测报告
- 生产环境定时备份与保留策略

## 数据快照与恢复

```bash
# 停止教研后端后导出 H2 全量快照（入库）
cd research-platform/server && ./db-export.sh

# 导出 MySQL data-only 数据包（入库）
cd research-platform/server && ./db-export-mysql.sh

# 新环境启动：data/wisestar_research.mv.db 缺失时自动导入 db-snapshot/wisestar_research.sql
./start-preview.sh
```

- H2 快照：`research-platform/server/db-snapshot/wisestar_research.sql`
- MySQL 数据包：`research-platform/server/db-snapshot/wisestar-research-mysql.sql.gz`
- H2 运行库 `research-platform/server/data/wisestar_research.mv.db` 被 `.gitignore` 忽略；H2 文件库单进程独占，导出前必须先停后端，禁止启用 `AUTO_SERVER`。

## 配置

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `SERVER_PORT` | `7010` | 后端端口 |
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | H2 文件库 | 生产改用 `--spring.profiles.active=mysql` |
| `OPEN_RESEARCH_BASE_URL` | `http://127.0.0.1:1991` | AI 自习室地址 |
| `RESEARCH_OPEN_TOKEN` | `dev-research-token` | 服务令牌，生产必须覆盖 |
| `RESEARCH_JWT_SECRET` | 开发密钥 | JWT 签名密钥，至少 32 字符 |
| `RESEARCH_COOKIE_PATH` | `/` | 生产设为 `/research` |
| `VITE_BASE_PATH` | `/` | 生产设为 `/research/` |
| `VITE_API_BASE` | 开发 `/api`，生产 `${BASE_PATH}api` | 前端接口前缀 |

## 部署

参考 `deploy/nginx.example.conf`：单域名下教研前端挂 `/research/`、后端挂 `/research/api/`，AI 自习室沿用 `/` 与 `/api/`。远端只读接口 `/open/research/v1/**` 只在回环地址暴露。

## 文档

- 需求：`.monkeycode/specs/2026-11-23-teaching-research-platform-v2/requirements.md`
- 设计：`.monkeycode/specs/2026-11-23-teaching-research-platform-v2/design.md`
- 接口契约：`contract/open-research-v1.yaml`
- 开发约定：`AGENTS.md`
