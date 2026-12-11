# Wisestar · 智慧星 AI 自习室系统

面向线下门店 K12 场景的自习室教学与管理系统，由开源项目「卷王 SurveyKing」(v1.10.0) 改造而来。

系统覆盖**教学管理后台**（管理员/教师/校长/学管师）与**学生自主学习端**两大使用面：后台负责题库、知识体系、练习布置、学员督学与数据统计；学生端提供研习（章节/小节/知识点）、试炼与专项练习、错题本、今日任务、学习币与星星成长激励。

## 仓库结构

```
wisestar/
├── server/                  # 后端 Spring Boot 多模块（Maven）
│   ├── api/                 # 启动模块（fat jar 构建入口，端口 1991）
│   ├── rdbms/               # 数据库访问与业务实现（MyBatis-Plus + H2/MySQL 种子）
│   └── shared/              # 共享常量（权限点/内置角色/权限树）与通用工具
├── wisestar-client/         # 学生端 + 管理端前端（React 19 / antd 6 / Vite）
├── research-platform/       # 教研平台（独立后端 7010 + 前端 3100，独立库）
└── docs/                    # 开发维护日志、需求文档、系统文档、进度总览
```

> 原仓库根部的 `website/`（SurveyKing 官网）、`client/`、上游英文 README 等残留已在整合时移除；版本历史中仍保留。

## 技术栈

| 层次 | 技术 |
|------|------|
| 前端 | React 19 / antd 6 / zustand / Vite（端口 3000，`/api` 代理到后端 1991） |
| 后端 | Spring Boot 2.7.7 + Undertow，Maven 多模块，JDK 17 |
| 数据库 | 本地开发 MySQL 8（主站库 `wisestar`、教研库 `wisestar_research`）；云端预览 H2 文件库 |
| 主要依赖 | MyBatis-Plus、RSA 登录加密（jsencrypt）、角色-权限点鉴权（`@PreAuthorize`） |

## 快速运行

```bash
# 1) 构建后端（注意必须 clean，防止旧 jar 残留）
cd server && mvn clean package -DskipTests

# 2) 启动后端（preview 内置 H2；库文件缺失且存在快照时自动恢复，否则按种子初始化）
./start-preview.sh

# 或手动启动（不自动恢复快照）
cd server/api && java -jar target/wisestar-v1.9.0.jar --spring.profiles.active=preview

# 3) 启动前端（另开终端；本地开发走 dev profile + MySQL 时后端端口为 7007）
cd wisestar-client && npm ci && npm run dev
```

教研平台（独立后端 7010 / 前端 3100，经主站 `/research/` 进入）：

```bash
cd research-platform/server && mvn clean package -DskipTests && ./start-preview.sh
cd research-platform/client && npm install && npm run dev
```

默认管理员账号：`admin / 123456`（RSA 加密传输，登录后 Cookie `sk-token` 持久 7 天）；教研平台内置管理员同为 `admin / 123456`。

前端如需代理到非默认后端端口，修改 `wisestar-client/.env.local` 的 `API_TARGET`。

## 运行环境与配置

- **云端（preview profile）**：H2 文件库，种子脚本幂等（`CREATE TABLE IF NOT EXISTS` + `ALTER ... ADD COLUMN IF NOT EXISTS` + 内置角色 `UPDATE` 收敛），重启即自动补齐结构与权限。云端预览无持久化卷，H2 库会随容器重建丢失；数据持久化靠 **H2 SQL 快照**：主站停止后端后执行 `server/db-export.sh` 导出到 `server/db-snapshot/wisestar.sql`，教研平台执行 `research-platform/server/db-export.sh` 导出到 `research-platform/server/db-snapshot/wisestar_research.sql`（均需提交），新环境启动脚本会自动导入。MySQL 数据包分别用 `server/db-export-mysql.sh` 与 `research-platform/server/db-export-mysql.sh` 生成。注意勿启用 H2 `AUTO_SERVER`（容器主机名解析会导致启动失败）。
- **运行期文件数据（图片/附件）**：`server/api/files/`（约 836MB / 2002 个文件，被 `.gitignore` 忽略）不在 Git 内，全新环境缺失会导致 `t_file` 引用的图片经 `/api/file?id=` 返回 404；执行 `server/fetch-files.sh` 从 GitHub Release 资产 `data-20260930` 下载、逐片校验并自动恢复。
- **英语课程音频**：默认由服务端 Piper 按需合成；需要发布即秒开时，先停 preview 后端，执行 `bash server/tts-pregenerate.sh` 生成 `server/tts-cache/` 与 `server/tts-cache.tar.gz`（均 gitignore），再把 tar 解压到云服务器的 `ENGLISH_TTS_CACHE_DIR`。本地预览的 `start-preview.sh` 检测到 `server/tts-cache/` 会自动使用；生成与线上必须保持相同音色路径、语速和缓存版本。
- **本地（dev profile）**：MySQL 8，`server/rdbms/src/main/resources/scripts/init-mysql.sql` 为完整种子脚本；H2 版为 `init-h2.sql`。**改动数据库结构或权限时两份脚本需同步修改**。
- 端口：前端 3000，后端 1991（preview）/ 7007（dev）。

## 文档

| 文档 | 内容 |
|------|------|
| `docs/开发维护日志.md` | 改造全过程逐节记录（背景/改动/踩坑/验证），后续开发优先阅读 |
| `docs/AI自习室系统开发路线图.md` | 五大板块蓝图与现状盘点，规划依据 |
| `docs/Wisestar智习系统学生端需求文档V2.0-完善版.md` | 学生端需求规格 |
| `docs/学员积分与学币规则说明.md` / `docs/学员学习评价与薄弱点规则说明.md` | 积分·学币账本、学习评价与薄弱点规则 |
| `docs/题目批量导入模板说明.md` / `docs/AI教辅资料结构化任务模板.md` | 题库批量导入与 AI 教辅内容结构化模板 |
| `docs/完整操作链路-登录答题评分.md` | 端到端操作链路说明 |
| `docs/源码讲解-英语AI单元内容生成模块.md` / `docs/源码讲解-问卷创建与管理模块.md` | 核心模块源码导读 |
| `docs/项目进度总览.md` | AI 自习室与教研平台已完成/未完成进度、数据快照与恢复入口 |
| `docs/项目词典.md` | 术语表 |
| `.monkeycode/` | AI 协作会话上下文与项目记忆（非产品文档） |

## 来源与许可

本项目由 [SurveyKing](https://github.com/javahuang/surveyking)（javahuang，MIT License）改造衍生；改动记录见 `docs/开发维护日志.md`。保留上游 LICENSE。
