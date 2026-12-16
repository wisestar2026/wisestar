# AGENTS.md

本文件面向在此仓库工作的 AI/自动化编码代理，给出必须遵守的构建、运行、数据库与提交约定。人类开发者请先读 `README.md` 与 `docs/开发规范.md`。

## 项目概览

wisestar（智慧星 AI 自习室）由开源项目 SurveyKing 改造而来，后端 Spring Boot 多模块（Maven / JDK 17），前端 React 19 + antd 6 + Vite。仓库统一在 `main` 分支开发，不新建分支。

## 模块与依赖方向

- `server/api`：唯一启动入口（`SurveyServerApplication`），Controller 层，端口 1991（preview）/ 7007（dev）。
- `server/shared`：统一响应/分页/异常/鉴权/常量/DTO/服务接口。
- `server/rdbms`：实体、MyBatis-Plus Mapper、Service 实现、数据库种子脚本。
- `server/ai`：AI 对话能力。
- `wisestar-client`：前端 SPA，开发端口 3000，`/api` 反向代理到后端。
- `research-platform/server`：教研平台独立后端（Spring Boot 2.7.7 / JDK 17 / MyBatis-Plus），包名 `cn.wisestar.research`，端口 7010，独立库 `wisestar_research`。
- `research-platform/client`：教研平台独立前端（React 19 / antd 6 / Vite），端口 3100。

依赖方向固定为 `api → rdbms → shared` 与 `api → ai`，禁止反向或跨层直连。`research-platform` 不依赖任何 `server` Maven 模块，两套系统只通过 `/open/research/v1/**` 只读接口通信，禁止跨库 JOIN 或直连对方数据库。

## 构建与运行

```bash
# 后端构建（必须 clean，防止旧 jar 残留）
cd server && mvn clean package -pl api -am -DskipTests

# 后端启动（preview，内置 H2，库缺失时自动恢复快照）
cd server && ./start-preview.sh

# 前端
cd wisestar-client && npm ci && npm run dev

# 教研平台后端（独立 H2，首次启动自动建表；库缺失时自动从快照恢复。7010 仅内部使用，浏览器不直接访问）
cd research-platform/server && mvn clean package -DskipTests && ./start-preview.sh

# 教研平台前端（3100 仅内部使用；主站 3000 的 /research/ 会反代到它）
cd research-platform/client && npm install && npm run dev
```

- **日常只开一个入口 `http://localhost:3000`**：`/` 主站、`/api` 主站后端、`/research/` 教研前端、`/research/api` 教研后端。3000 的 `vite.config.js` 已配好 `/research/`→3100、`/research/api`→7010，与生产 nginx 一致；`research-platform/client/.env.development`（已提交）固定 `VITE_BASE_PATH=/research/`、`VITE_API_BASE=/research/api`，本地可用 `.env.local`（gitignore）覆盖。只联调主站时可以不启动 7010/3100。

- 教研平台内置管理员 `admin / 123456`；老师账号走 AI 自习室只读校验，学员账号拒绝登录。
- 只读接口契约唯一真源：`research-platform/contract/open-research-v1.yaml`；服务令牌 `RESEARCH_OPEN_TOKEN`（默认 `dev-research-token`），生产必须覆盖且不得暴露到公网。
- 教研平台生产部署走单域名路径反代（`/research/` + `/research/api/`），示例见 `research-platform/deploy/nginx.example.conf`；会话 Cookie 名 `research-token`，`Path=/research`。

- 默认账号：管理员 `admin / 123456`，学员 `a000001 / 123456`。
- 英语朗读音频由服务端合成（Piper 神经语音，回退 espeak-ng）。首次部署执行 `bash server/tts-setup.sh`：装 `espeak-ng`/`lame`、建 `/opt/wisestar-tts/venv`、下载 `en_GB-jenny_dioco-medium` 英式女声（`bash server/tts-setup.sh` 按 `VOICE_NAME` 推导下载路径，默认即该音色）。配置在 `application.yml` 的 `english.tts.*`：`engine: piper`（`espeak` 用机械音；`none` 则前端播放直接提示失败，不再回退浏览器语音合成），`piper-bin`/`piper-voice` 可用 `ENGLISH_TTS_PIPER_BIN`/`ENGLISH_TTS_PIPER_VOICE` 覆盖，缓存目录默认 `${java.io.tmpdir}/wisestar-tts`（`ENGLISH_TTS_CACHE_DIR`）。`speed: 109` 是 espeak 词/分口径（≈常速 0.75 倍），Piper 侧按固定基准 145 换算 `--length-scale`（改小 speed 才会真正放慢，旧实现以自身为基准导致配置无效）。学员端打开跟读/单词页会在后台批量预热音频（**必须用学员端实际播放语速预热**：练习页 125、课文默认 109，缓存键含语速，语速对不上的预热无效；只预热单页 ≤60 词，整册取干扰项池不预热）。`english.tts.daemon: true` 同时启动句子/课文（109）与单词练习（125）两个常驻 Piper 进程：模型只加载一次，首次点击也在 1s 内（每个常驻进程约 170MB，`daemon-max: 2`、`daemon-idle-seconds: 0` 常驻不回收、`preload-speeds: 109,125`；常驻进程只为 `preload-speeds` 里的语速启动，其他语速即使名额空着也只走一次性合成）。常驻合成以 Piper stderr 的 `Wrote <路径>` 行作为完成信号，读完即删该 wav；不要再按 RIFF 头长度轮询——Piper 边写边更新头部，早读会拿到半截音频。`max-chars` 必须 ≥ 最长跟读句（当前 516 字符，配置 600），否则「听原音」只读前半句；改 `read-aloud.json` 后要复核这个上限。`sentence-silence: 0.3` 是句号/问号/感叹号后的静音秒数，一次性合成、常驻进程、批量预热三处 Piper 启动都要带 `--sentence-silence`。缓存键带版本号（当前 `v3`），改合成链路时递增即可让旧音频整体失效；前端 `api/englishStudent.js` 的 `TTS_AUDIO_VERSION` 必须同步递增，否则浏览器 7 天 HTTP 缓存会继续返回旧音频。缓存命中后单次响应约 10ms。课程静态音频可用 `bash server/tts-pregenerate.sh` 全量预生成：扫描句子/单词/课文跟读/语法课本原文与例句，句子/课文/语法按 109、单词按 109 与 125，已缓存自动跳过，产物写入 `server/tts-cache/` 并打成 `server/tts-cache.tar.gz`（均 gitignore），`start-preview.sh` 检测到该目录会自动把 `ENGLISH_TTS_CACHE_DIR` 指过去；预生成与线上必须使用同一 `CACHE_VERSION`、音色路径和语速，云端把 tar 解压到 `ENGLISH_TTS_CACHE_DIR` 即可命中，改音色/语速/缓存版本后要重跑，preview H2 运行前需先停后端。管理端句库/词库列表会回填 `audioCached`（句子 109、单词 109/125）并支持试听，用于查看语音包是否已预生成；缓存检查只放在管理端列表，学员端大列表不要逐行查缓存。不要给 20 句以上的句子列表/句库页做整页批量预取：常驻 Piper 是单队列，点击会排在几十条预取后面反而等十几秒，句子页只在真正点击时合成。单词练习页不自动朗读（题目出现、作答揭晓、切题都静音），只有点「听发音」或点单词本身才播，别再改回自动播；每次朗读先停上一段并用播放令牌丢弃过期请求，避免旧音频串到新题上。mp3 固定 64kbps（32kbps 齿音发闷、带压缩杂音，语言学习不可接受）；缓存键含引擎/音色/语速/文本，改音色或语速自动失效。
- 英语各功能的返回一律回到所属大板块：单词练习 / 单词情景对话回 `/student/english/word?unit=`，句式情景对话回 `/student/english/sentence?unit=`，语法练习回 `/student/english/grammar?unit=`；从智能复习进入的单词练习与语法练习（`from=review`）回复习页；阅读理解、课本跟读、单元练习属于学习中心一级模块，回 `/student/english`。作答页顶部要有可见返回按钮，别只留浏览器后退。
- 检测单元接口 `/student/detect/units` 的 `name` 只有「Unit 1」这类短名，英语内容包单元名是「Unit 1 What's on your plate?」全名；学员端把全名匹配到检测单元（取 `chapterId`）必须用 `utils/english.js` 的 `matchDetectUnit`（按名称前缀 + 分隔符/结尾匹配，避免把 Unit 10 当成 Unit 1），不要再用 `u.name === unit`；检测单元完全匹配不到（如九年级上册内容包是 Unit、检测树却是 Module）时仍按单元全名组卷，`chapterId` 传空即可，不能直接进「暂无可用单元练习」空态。**语法学习页（`EnglishGrammarLearnPage`）的练习入口题量必须以真实语法组卷为准**（`POST /english/student/unit-paper` 且 `module=语法`），不要用 `/student/detect/units` + `matchDetectUnit` 判定：九年级检测树是外研 `Module X`、英语内容包是人教版 `Unit X`，匹配不到会把入口误判成 0 题并显示「该单元暂无绑定练习」（九上 8 单元实际各有 23–24 题）。
- 语法点自 2026-11 起按结构化字段维护：`structure`（结构公式）、`textbook`（课本原句 JSON，含 `source`）、`samples`（例句 JSON，含 `note`）、`exercises`（例题 JSON，`type=choice|build`，带 `answer`/`explanation`）；学员端重点语法页依次渲染「结构 → 课本原文 → 例句 → 例题」，例题只展示前 3 条并高亮正确项。`exercises` 列沿用 H2 `json` 类型，按字符串写入会被二次编码，读取时必须解包成原始 JSON 文本（`EnglishGrammarServiceImpl`/`EnglishStudentServiceImpl` 的 `unwrapJsonText`），否则前端会拿到套了一层的字符串。AI 批量补齐走 `POST /english/grammar/ai-enrich`（`EnglishAiPackService.generateGrammarPreview`），先预览再逐条/整体入库，提示词见 `AiPromptKeys.EN_PACK`。
- 七、八年级每个单元语法页自 2026-12 起都有一个「本单元单词固定搭配」语法点（`erjgr8a0103` 及新增 `erjgr7a*/7b*/8b*` 系列）：搭配取本单元真实词组，`grammar-content.json` 写讲解/结构，`grammar-examples.json` 以 `mode=replace` 写课本原句、例句与 4 道选择题；专名、计量单位和带 `sth/sb` 的占位搭配不进入选项。新增单元时同步在这两个 JSON 补一条，重启由 Seeder 幂等写入。
- 初中英语单元测评自 2026-12 起对七、八年级 34 个单元走「五类大题整卷」：`english/skill-questions/{7a,7b,8a,8b}.json` 按单元保存 `pronunciation/wordform/rewrite/translation/wordbank` 各 2 个大题、每个大题 4 小题，共 10 段 40 题，题目 ID 全局唯一，内容键 `skill:<id>`；`POST /english/student/unit-paper/paper` 按 `skill:` 返回 `EnglishUnitPaperView`（带 `sectionKey/sectionTitle/sectionInstruction/optionUnderlines/blankLabels`），题库缺失时返回空 sections 供前端回退阶梯卷。语音题优先本单元单词音标，用 3+1 最小对立；词形题优先课文原句；句型转换按整句判分并支持 `@` 多解；汉译英每空一词；选词填空每段 4 题共 10 词框。改题库后必须重新打包后端（资源在 rdbms jar 内）再重启。
- 单元练习默认 36 题（上限 40，管理端可选 10/15/20/36）：`EnglishUnitPaperServiceImpl` 先按三模块均分名额（默认 36 题 ≈ 12/12/12），每个模块内 `takeModule` 按知识点权重分配（薄弱知识点 priority==0 权重 2，其余 1），再按知识点 D1→D5 阶梯取题，最后用 carry 把空出的名额补到其他模块；不要改回纯平均或不加权。单元题量不足时优先往 `t_english_sentence` 和该单元语法点的 `examples` 补同主题句子（会同时派生单词、句式、语法题），不要复制旧题硬凑。语法融合题同时派生「选正确形态」（Radio/FillBlank）与「连词成句」（build），例句连词成句优先选非课本原句，且与句式模块原句重复时跳过，避免跨模块重题。
- 英语题目难度自 2026-12 起统一为 D1~D5 五档（`StudentQuestionView.difficulty`、`EnglishDifficultyUtil.getDLevel()`、`QuestionCard.DIFFICULTY_LABELS` 同一口径）：单元练习/检测/诊断都可按 D1~D5 或 easy/medium/hard（D1 / D2~D3 / D4~D5）筛选。定级按黄冈考情口径：先由「词汇 / 语法 / 句式 / 设题」四维度各得 L1~L5（`vocabRank/grammarRank/syntaxRank/trapRank`），再按题型权重加权（`EnglishDifficultyUtil.QuestionType`：单选/填空/完形/阅读/判断各有权重，`Demand` 自动映射题型），句长分档随年级放宽实现「7 年级 L5≈8 年级 L3-4」，小学遇定语从句/虚拟语气自动降到 D4 以内；新增按题型入口用 `evaluate(..., QuestionType, ...)` 重载，旧调用不变。英语知识点检测走独立接口 `POST /english/student/detect-paper` 与 `/detect-submit`（`EnglishDetect*` DTO，`EnglishUnitPaperServiceImpl.detectPaper/detectSubmit`），只考单词/句式/语法，可追加整篇完形（15 空按 1 道大题计入报告），不写练习记录；检测交卷按请求 `units` 回读题目，缺标签时从内容键/词句库反推单元。学习诊断 `diagnose-paper` 支持单元、题量、题型、难度配置，排除阅读/完形。
- 句式通关进度只按答对统计：圆环取 `EnglishSentenceView.angleCorrect`（`t_memory_review_log` 里 `correct=1` 的角度），顶部进度条按 `correctCount > 0` 的句数，`angleUsed` 含答错角度不得用于进度；从题型返回时重新拉 `sentences` 与 `unit-pass`，题目顺序每次进入都 `shuffle`（含综合练习），别改回固定题序。
- 单词/句式「完全掌握」自 2026-12 起按**必做题型池全部答对**判定，掌握度改用加权覆盖度（旧「双证据」`familiarity≥3` + 正确率降级为参考，不再决定通关）：必做池与难度权重唯一真源是 `EnglishExamAngle`（单词 `word-meaning/meaning-word/word-listen/word-collocation/word-dictation`，权重 1/2/2/3/4；`image-word` 依赖配图、多数内容包无图，排除；句式 `listen-build/build/fill/zh-en/en-zh/listen-meaning/scenario/dictation`，权重 2/2/2/3/3/3/4/5）；`coverageRate = 已答对必做角度权重和 / 必做总权重`，`fullyMastered = 必做角度全在 angleCorrect`（答错只进 angleUsed）。`EnglishMastery` 只做委托，`fillLearningState`/`fillSentenceFamiliarity` 回填 `angleCorrect/requiredAngles/coverageRate/fullyMastered`；`EnglishUnitProgressView` 用 `wordCoverage/wordFullyMastered/sentenceCoverage/sentenceFullyMastered`，`sentencePassRate` 与 `countSentenceMastered` 都按完全掌握统计；单词/句式通关页顶部进度、英语中心组卡片百分比与「掌握 X/Y」统一用 `coverageRate` + `fullyMastered`。`word-meaning` 同时承载「单词记忆」与「看英文选中文」，两者共用角度编码，权重按较低档计。
- 英语错题本（`EnglishWrongBookPanel`）自 2026-12 起只收录阅读理解、完形填空、单元练习三类交卷错题：`wrongQuestions` 按 `t_english_wrong_question.module in (reading, cloze, unit)` 过滤，按单元分组逐题展示；检测记录聚合与单词/句式/语法练习的错题都不再进入错题本。单词、句式、语法练习的错题统一走智能复习（`/english/student/review/candidates`）：候选返回 `coverageRate/fullyMastered`，完全掌握（必做题型全对）的知识点不返回，且只要写过单词/句式/语法本（已学过）就进入列表；复习页单元之间与单元内知识点都按加权覆盖度由差到好排序，条目展示覆盖度百分比。
- 单词复习队列只取 `english_word_book.next_review_time <= now` 的到期词，按 `next_review_time` 升序、同拼写去重，单次上限 `MAX_WORD_REVIEW = 20`（旧「三/四年级 20、五/六年级 30」的凑量逻辑已废弃）；无到期词返回空列表，复习页显示「本次 0 词」并把开始按钮置灰。复习页卡片的「应复习/陌生/一般/熟练词数 + 涉及单元」由 `/english/student/review/word-summary` 给出（与队列复用同一 `dueWords` 取词，概览不限量、队列截 20），别再在前端按当前 20 词反推总数。到期词可能不足 4 个，四选一的干扰项从整册 `word-book` 取，只有出题目标来自复习队列。
- 小学（外研版三至六年级）章节练习自 2026-12 起追加「语音辨析」：`EnglishUnitPaperServiceImpl` 按本册 `t_english_word.phonetic` 即时生成（内容键 `pron:版本:年级:册别:单元:序号`，不落库、不写种子），从 `ee/ea/oo/ow/ou/ai/ay/oa/ar/er/ir/or/ur/th/ch/wh` 字母组合找「同组异音」组 3:1 四选一，首轮优先本单元词，单单元 4–6 题；语音题不占普通模块配额，`generate` 单独追加、交卷按内容键回读，随机种子固定为单元维度保证两次组卷/交卷一致；音标含互斥读音（如 with 的 /ð/ 与 /θ/）直接弃用；画线组合必须独立成组，board 的 ar、door 的 or、colour 的 ur、picture 的 -ure 这类被更大元音组合吞掉的一律跳过（`validPatternPosition`）。`t_english_word.phonetic` 里 desert（沙漠，名词）应写 `ˈdezərt`，误写成动词读音 `ˈdezɜːrt` 会让 er 辨析的答案出错。小学模块配比改为「单词 2 : 句式 2 : 语法 1」加权（`allocateModuleSlots`），突出单词与课本原句；初中仍三模块均分。新增小学语音规则时只改 `PRON_PATTERNS` 与 `buildPrimaryPronunciations`，不要再写第二套音标题库。
- 情景选句（`EnglishFusionQuestionFactory.sceneChoice`）必须一题一解：多句原文用 `splitSentencesZh` 按 `。！？!?` 与英文逐句对齐后出题，中英句数对不上就整段跳过；干扰项排除与正确句互为词干子集的近义句（`isSceneParaphrase`，如 the balloons / the red balloon），否定/疑问/主语代词不同则保留；带 `/` 的合成句、被切碎的半句不进选项，干扰项不足两个时整题跳过。
- 每日首次进入 `/student/english` 的强制巩固弹窗（`WordDrillModal`）走 `GET /english/word/drill?limit=10`，与上面的复习队列是两套口径：先取「最近答错（wrongCount>0）或复习到期」且未熟悉（familiarity<3）的词，不足 10 个时用其它未熟悉词按熟练度低/复习时间早补足到 10，仍不足时用当前单元词库兜底（请求需带 version/grade/term/unit），保证每天固定 10 词（**硬上限 10**）。不要把硬上限从 10 改回 20，也不要去掉补足逻辑。弹窗内「题目问法 + 单词 + 音标」统一居中（样式 `.eng-drill-modal` 作用域，只影响弹窗、不影响单词练习页）。
- 到期与薄弱判定自 2026-11 起统一由 `MemoryReviewService`（FSRS-5 + SM-2 冷启动，表 `t_memory_schedule` / `t_memory_review_log`）维护：`reps<2` 走 SM-2，之后走 FSRS-5，目标保持率 0.9；薄弱进池六条（R<0.6、连错 2 次、输出题错、攻克后复发、连续两次假会 `fragile`、累计正确率 <60% `low_accuracy`），攻克需复习前 R<0.85、本次与上一轮评分均 ≥3、换角度（知识点无角度时自动满足）、输出薄弱需输出题达标、复习后 S≥7 天；重做/补答（`firstAttempt=false`）不重复入账，避免「首答错重做对」洗白记忆强度。旧 `EnglishReviewScheduler` 固定档位与「最近 5 次加权正确率」已降级为回写口径，新代码不要再用它们做调度或薄弱排序；调度结果会回写 `*_book`、`t_english_learning_state`、`UserKnowledgeProgress` 与 `UserWeakKnowledge`，别在别处重复覆盖这些字段。
- 阅读理解种子 `server/rdbms/src/main/resources/english/reading-articles.json`（外研 3-6 共 265 篇 / 53 单元，人教 7-9 共 168 篇 / 42 单元，人教每单元固定 4 篇；另有 2026-12 从逐题台账并入的中考真题 174 篇：九上 112、九下 15、八年级 32、七年级 15，资源合计 607 篇）必须中英逐句对应，结尾只收束故事情节，不写「这告诉我们 / 写作手法」式点评；同一英文句不得跨篇复用（≥5 词重复即视为模板串篇）；每篇固定 4 题，正确答案在文内只有一处依据。改完重启后端由 `EnglishReadingSeeder` 按单元整体覆盖 `reading_content`，不要手工改库。
- 2026-12 起人教九年级下册按 2024 新教材登记 5 个单元（`Unit 1 Let's Celebrate!`、`Unit 2 A Look into the Past`、`Unit 3 A Taste of Art`、`Unit 4 Reduce, Reuse, Recycle`、`Unit 5 Open to New Beginnings`），单词/句式/语法讲解暂留空；每单元由 `exam-questions.json` 补 30 条语法真题，阅读/完形各 3 篇真题。七、八年级阅读/完形真题按「七年级每单元 1 篇阅读、八年级每单元 2 篇阅读 + 1 篇完形」从逐题台账下沉，八年级真题量高于七年级。
- 完形填空（`/student/english/cloze`）走「首次访问 AI 生成 + 缓存」：`EnglishClozeServiceImpl` 首次读取时用单元单词/句子调 AI，按 15 空生成 1–2 篇（`count` 默认 2，结果存 `t_english_scenario_pack.cloze_content` 的 `{"articles":[...]}`），后续直接读缓存并按内容稳定乱序选项。生成提示词输出**行式文本**（`TITLE:/PASSAGE:/TRANSLATION:/BLANK n: 选项A | 选项B | 选项C | 选项D | ANSWER: A | 解析: ...`）而非 JSON，避免 15 空长 JSON 转义失败；`normalize()` 优先解析行式、保留宽松 JSON 作回退。正文空位由 `renumberPlaceholders` 按出现顺序重编号为 `{{1}}~{{15}}`（容忍模型编号重复/跳号，并接受 `___` 裸空位），所以正文里空位数量必须恰好 15；选项切分兼容全角竖线、`A.` 字母序列，单篇生成失败时保留已成功篇目。静态种子 `english/cloze-passages.json` 由 `EnglishClozeSeeder`（`@Order(9)`）按「版本+年级+册别+单元」幂等写 `cloze_content`，改完需重新打包 jar 再重启。前端左文章右选项、判分 0–100，练习记录 `module=cloze`。
- 阅读/完形解析自 2026-12 起统一为**详细五段式**（`①思路②逻辑③为何选④搭配⑤考点`），每条以 `\n` 分行存储，前端 `EnglishReadingPage.css` 的 `.eng-read-explain-body` 与 `EnglishClozePage.css` 的 `.eng-cloze-explain` 用 `white-space: pre-line` 原样换行。批量增强走 `POST /english/ai/explain`（`EnglishExplainApi`，权限 `english:word:ai`，DTO `EnglishExplainEnrichRequest`，实现 `EnglishExplainServiceImpl`）：行式协议 `N::解析`，按题目/空位顺序返回，条数不符抛 `ValidationException` 供脚本重试；只改 `explanation`，正文/选项/答案不动，增强要引用原文关键词、说明干扰项排除，禁空话。种子 `reading-articles.json`（607 篇）与 `cloze-passages.json`（193 篇）中非真题篇目已全量增强；真题篇（阅读 174 / 完形 119，`exam:true`；阅读九上 112、九下 15、八年级 32、七年级 15；完形九上 88、九下 15、八年级 16）来自 2013–2024 安徽/福建/北京及 2026-12 逐题台账清洗后的各省市中考真题，保留中考原解析与题干原文下划线。改完需重新打包重启由 Seeder 覆盖，Seeder 对已有单元只同步真题、不覆盖后台人工维护内容。

- 阅读/完形/套卷解析自 2026-12 起新增**独立「考点 / 做题技巧」字段**，不改动原解析文本（尊重「真题保留原卷解析」约定）：`EnglishReadingView.Question` 与 `EnglishClozeView.Blank` 增加 `knowledgePoint`、`tip`，`DetectReportView.Detail` 增加 `tip`。字段在服务层读取时用 `EnglishExplainHint`（`core/uitls`）按题型派生——阅读按「细节理解/词义猜测/推理判断/主旨大意/数字计算/正误判断」给考点与该题型做题技巧，完形按选项同源词形与解析关键词判「语法结构/词汇辨析/词汇与上下文」，套卷选择/填空按模块（单词/句式/语法）与题型（FillBlank）给技巧，`EnglishUnitPaperServiceImpl` 组卷报告同步。前端 `EnglishReadingPage`、`EnglishClozePage` 在解析下方渲染「考点：/技巧：」，`EnglishPracticeResult.ResultItem` 渲染 `item.tip`；上报记录（`recordEnglishPractice`）的 items 已带 `knowledgePoint`/`tip`，故「上次作答」弹窗与套卷结果一致可见。新增题型只改 `EnglishExplainHint` 一处，勿在页面里另写判断。`exam-questions.json` 的中考真题分析须逐题自检：禁「仅回显答案」「A.stopped B.surprised」这类错位残句，答案必须落在 `options` 内（3 道曾因答案与解析错位被纠正：at most / was watching / entertainment）。

- 后台英语组卷（前端 `/english/unit-paper` 的 `UnitPaperManagePage.jsx`，后端 `EnglishPaperApi` + `EnglishPaperServiceImpl`）自 2026-12 起「按学员」组卷支持筛选：先 `GET /english/paper/student-options?studentId=` 取该学员未消灭错题汇总的题型（`reading`/`cloze`/`unit`）与单元（按错题数倒序，薄弱在前）；`POST /english/paper/wrong` 接受 `modules`、`units`、`prioritizeWeak`（默认 true，按 `wrongCount` 倒序、再按最近做错时间），仍然只取错题，阅读/完形整篇输出。错题 `module` 只有 `reading`/`cloze`/`unit`（单词/句式/语法练习错题不进错题本），故「题型」即这三类；筛选与排序口径只改 `EnglishPaperServiceImpl`，不要在前端另算。
- 人教版情景对话（单词情景 + 句式情景）种子 `server/rdbms/src/main/resources/english/scenario-packs.json`，由 `EnglishScenarioSeeder`（`@Order(3)`）按「版本+年级+册别+单元」只写 `word_content` / `pattern_content`，保留阅读列；重新生成时更新该 JSON、重新打包后端 jar（`cd server && mvn clean package -pl api -am -DskipTests`）后再重启——资源打进 rdbms jar，只重启旧 jar 会继续按旧数据覆盖库。句式情景 `pattern_content` 自 2026-11 起统一为每单元 3 个 A/B 情景（每组 3 对问答=6 turns、3 个作答轮，共 126 情景）：纯英文、B 的回应必须贴合 A 上一句语境；数据里正确答案恒为 `answerIndex=0`，由后端 `EnglishScenarioPackServiceImpl.shuffleOptions` 旋转打乱，前端不要假设正确项位置；干扰项取自本单元句式语料（`all-sentences`），剔除含 `/` 的合成句；英文撇号统一用直引号 `'` 与库内句式一致。
- 外研版三至六年级句子种子写在 `server/rdbms/src/main/resources/scripts/init-h2.sql` / `init-mysql.sql`（id `eswyNNNN`），单元名必须与内容包全名完全一致（如 `Welcome to school`、`Unit 1 Let's be friends!`），禁止写 `Unit 1` / `Welcome` 短名：`EnglishUnitServiceImpl.buildUnits` 会按句子单元名派生出没有单词/语法的空单元，学员端侧栏出现重复单元。现三上~六上 43 个单元各 12 句（三下 Unit 4/Unit 6 为 13），新增补句只用 `INSERT ... SELECT 'eswy9NNN' ... FROM DUAL WHERE NOT EXISTS (version/grade/term/unit/en)` 且不要复用已有 id；preview 的 `spring.sql.init.continue-on-error=true` 会吞掉主键冲突，改种子后必须重新 `mvn clean package -pl api -am -DskipTests` 再重启。六年级下册仍为旧 `Unit 1~10` 短名数据，未纳入本轮。**外研 3-6 句子种子已自足**：只跑 init 脚本、不恢复快照也能得到 43 单元 518 句（41×12 + 三下 Unit 4/Unit 6 各 13），历史上只存在于快照的数字 id 句已迁移为 `eswy9185~eswy9222`；`eswy0265` 已与线上文本（`Apples with no peel taste better.`）对齐。修改已有句子的 `en` 时必须同步处理 id 守卫，否则旧的同 id 行会让新句在 `continue-on-error` 下被静默跳过。外研版七/八/九年级 684 句（id `esjn00001~esjn00684`，内容真实且已有订单/学习记录引用）同样必须同时存在于两份脚本，`init-mysql.sql` 曾漏掉这批数据，已补齐；两份脚本的 `t_english_sentence` id 集合应始终一致，改动后可用脚本比对 id 差集。
- 人教初中单词情景（`word_content`）自 2026-11 起按「单元词按 section+id 排序 → `planWordChunks` 均分 4–8 段、每段 6–10 词」生成：每段是一次完整的 A/B 剧情对话（有起因经过结果、8–14 轮），本段每个目标词至少 1 个 `___` 空位，句子 `zh` 是整句翻译、答案词不给中文提示；模型给的 `speaker` 常连排或从 B 开始，`EnglishScenarioServiceImpl` 统一按行序强制 A/B 交替并清理残留方括号。管理端 `POST /english/scenario-pack/generate` 可带 `wordOnly=true` 只重做单词情景、不动句式；批量重做更新 `scenario-packs.json` 后必须先重新打包（资源在 rdbms jar 内）再重启，由 Seeder 幂等写入。
- 后台英语版本/年级下拉只保留「外研版 三/四/五/六年级 + 人教版 七/八/九年级」，统一从 `wisestar-client/src/utils/englishOptions.js` 取（`ENGLISH_VERSION_OPTIONS` / `ENGLISH_GRADE_OPTIONS` / `gradeOptionsOfVersion` / `versionsOfGrade` / `versionAfterGrade` / `gradeAfterVersion`），年级随版本联动；新增英语后台页不要再各自写死 `VERSIONS` / `GRADES`。
- 英语版本与年级是「弱关联」：年级下拉始终列三至九年级，选三~六年级收敛到外研版、选七~九年级收敛到人教版，前端由 `useStudentStore`（学员端）与 `englishOptions`（后台）统一处理，后端统一用 `server/shared/.../core/uitls/EnglishTextbook.java` 判定合法组合（`gradesOf`/`versionsOf`/`isValidPair`），建单与学习科目也走同一规则；不要再写第二套映射。
- 年级枚举（一年级~九年级）统一从 `wisestar-client/src/utils/gradeOptions.js` 取：`GRADE_VALUES` 给字符串下拉，`GRADE_OPTIONS` 给 `{value,label}`，`useStudentStore.GRADES` 也由 `GRADE_VALUES` 派生；订单、资源库、知识点/章节/小节管理、教研节点编辑不要再各自复制一份年级列表。
- 复习队列走 `t_english_word_book` / `t_english_sentence_book` 的 `(user_id, next_review_time)` 复合索引（`idx_word_book_review` / `idx_sentence_book_review`，两份脚本都登记）；新增按用户取到期词/句的查询时沿用该索引列顺序，不要只过滤 `familiarity`。
- 人教版内容补全由五个幂等 Seeder 在启动时执行：`EnglishWordSectionSeeder`（`@Order(4)`，>40 词的单元按每节约 30 词切「重点词汇（1/2/3）」，中文数字旧名会迁移为阿拉伯数字，否则按 section 排序会得到「一、三、二」）、`EnglishGrammarContentSeeder`（`@Order(5)`，读 `english/grammar-content.json` 只替换占位讲解，拼接标题拆出的新行不存在才插入）、`EnglishSentenceSeeder`（`@Order(6)`，读 `english/unit-sentences.json` 按「版本+年级+册别+单元+英文」插入，已存在只补缺失 `zh`；插入 id 冲突说明旧实现留下过逻辑删除的残留行，seeder 会自动换后缀重试，勿手工改库）、`EnglishProperNounSeeder`（`@Order(7)`，读 `english/proper-nouns.json` 按「版本+年级+册别+单元+拼写」补入附录专有名词）、`EnglishGrammarExampleSeeder`（`@Order(8)`，读 `english/grammar-examples.json` 给语法点补/换例句与练习：`mode=replace` 整组替换 `examples`/`samples`/`textbook`/`exercises`，`mode=append` 只追加缺失例句和 `q` 不重复的选择题；例句全部不足 4 词视为占位自动替换）。`grammar-examples.json` 现覆盖 54 个语法点的 `textbook`/`samples`/`examples`/`exercises`（原先由 init 脚本里 54 条一次性 `UPDATE` 写入，已删除并迁入该 JSON）；`replaceAll` 用结构化比较（`sameJson`）跳过未变化字段，保证二次启动零写入。管理端手工维护的小节/讲解不会被覆盖。
- 语法练习题量：人教 42 单元各 20-24 题（选择题为主、纯英文题干），依赖单元语法点的 `examples` 与 `exercises`。`EnglishFusionQuestionFactory` 的 `grammarCloze` 对每条例句最多派生 3 道挖空选择题，`grammarExercise` 每道配置练习派生 1 题；补题优先往 `grammar-examples.json` 加例句/练习，别在页面里硬编码题目。
- 中考真题题库 `server/rdbms/src/main/resources/english/exam-questions.json`（classpath，不落库）：每条含 `id/version/grade/term/units[]/module/knowledgePoint/difficulty/title/options/answer/analysis/source`；`EnglishUnitPaperServiceImpl.loadExamQuestions` 启动后首次加载并缓存，按版本+年级+册别+单元命中后以 `exam:<id>` 为 contentKey 追加进 `loadQuestions`，题干前缀按来源区分「【真题】」/「【中考模拟】」（`source` 含「模拟」即后者）；`module` 取「单词/句式/语法」以参与模块过滤。判分走通用 Radio 逻辑（选项 id `exam:<id>#<index>`），交卷时 `loadQuestions` 会重新带回真题，因此真题必须自包含答案。新增真题只需往该 JSON 追加条目并重启，无需改库；来源字段务必写清（如 `2020年山东中考·单项选择`）。**只收人教版有对应语法点的题**：按「考点/考查」短语 + 正确答案形态判定归属单元，无法确信的一律丢弃（宁缺毋滥，避免超纲/错配）；剔除含图片、多空残缺、答案与解析「故选X」不一致的题；每题 `analysis` 必须是中文解析（现库 765 条：单选 725 + 句子填空 40，覆盖 2012–2024 各省市中考；九年级上册 8 个单元全覆盖，九年级下册 5 个单元各 30 条语法真题，七、八年级每单元最多 6 条，模拟题 0 条）。句子填空以 `type=FillBlank` 入库，运行时按题干真实空位数切分，汉译英用 `;` 分空、`/` 取第一个可接受答案；题干下划线原样保留。七、八年级章节练习先按原规则组 36/40 题，再追加该单元命中的全部真题，不占普通题量上限；九年级章节练习自 2026-12 起只保留语法（普通语法题 + 语法真题），总量收敛到约 30 题，单词/句式不再进入章节练习；单单元真题最多 30 条（`MAX_EXAM_PER_UNIT`，按内容键稳定排序后截断，保证组卷与交卷回读同一子集），避免一次练习上百题（阅读/完形走独立模块）。采集管线（夸克网盘真题 → doc/docx 抽文本 → 解析）为一次性脚本，产物不入库。
- 跟读（`/student/english/read-aloud`）打分是离线五项加权，口径是「判通顺、判漏读、提示差异词」，口音尽量不扣分：发音接近度 25%（MFCC+DTW，`1 - dist/8`，并用该学员 `localStorage` 历史距离中位数校准，带口音/换设备只掉几个点）、流畅度 25%（只把 ≥400ms 空档算卡顿、占比 32% 起扣）、完整度 20%（时长比 ±25% 满分）、语速 20%（整句跨度/原音 0.85~1.4 倍满分）、音量 10%。**频谱相似度仍只占 25%，不要把发音接近度调回主权重，也别把流畅度改回 250ms/8% 的严口径**——那会让「读得很标准只有 50 多分」。完整度 <35% 压到 45、<70% 压 65，发音接近度 <25% 压 60，音量 <25% 压 55。逐词反馈复用同一条 DTW 对齐路径，按「音节比例 + 原音能量低谷」估计词边界，输出「贴近原音 / 发音不够清晰 / 发音偏差较大 / 可能漏读」四档并只提示差异最大的词；这是对齐听感提示，不是 ASR。个人音色基线存 `localStorage`（`wisestar.readaloud.baseline.v1`，最多 12 条距离，只存数值不存录音），只把完整度 ≥55、音量 ≥25 的有效录音计入。算法不联网、不上传录音，也不校验「读的是不是这句话」（实测读别的句子也可能拿 90 分，只能靠完整度挡漏读）。
- 前端 `wisestar-client/.env.local`（gitignore）可设置 `API_TARGET`。
- 预览环境只有一个对外端口（前端 3000）。

## 前端性能约定（学员机常为十年前的笔记本）

- 页面一律 `React.lazy` 路由级懒加载；`vite.config.js` 的 `manualChunks` 只固定 `react`/`react-dom`/`react-router`/`katex`/`jsencrypt`，**不要把 antd/rc-* 聚成单块**（会把管理页组件全拉进首屏，实测 472KB → 176KB gzip）；`MainLayout` 也懒加载。
- `npm run build` = `vite build` + `node scripts/compress-dist.mjs`（预压 `.gz`）；`vite preview` 中间件按 `Accept-Encoding` 回 gz 并给带 hash 资源加 `immutable` 缓存，改动构建配置后需重启预览。
- 重型库按需动态加载（如 `jsencrypt` 在点登录时 `import()`）；首屏 gzip 预算约 300KB，新增全局依赖前先估算。
- 低配降级：`utils/perfLight.js` 自动判定（`hardwareConcurrency<=4`/`deviceMemory<=4`）并加 `html.low-perf`，`styles/low-perf.css` 关闭毛玻璃与无限装饰动画；`?perf=light|high` 可人工强制。
- 学员端新增样式避免 `backdrop-filter` 与大面积常驻 `animation`，需要时用 `low-perf` 类提供降级写法。
- 学员端页面按视口比例缩放：`styles/page-scale.css` 在 `:root` 提供 `--page-u`（及其原始值 `--page-u-raw`；1366→1px，宽屏按视口宽/1366 放大，封顶 1.75，≤760px 固定 1px）。学员端页面 CSS（首页/研习/知识点/检测/错题/档案/商城/英语/登录）与共用 `quiz-stage.css`、`QuestionCard.css`、`VirtualKeyboard.css`、`IconTile.css`、`wrongBookCharts.css` 的尺寸统一写 `calc(原px * var(--page-u))`；SVG 的 `size` 属性用 `utils/pageScale.js` 的 `usePageUnit()` 同步。顶部通栏在 `student.css` 里把 `--page-u` 局部封顶 1.2，避免宽屏徽标把它挤成两行；管理端 CSS 不要引用该变量。`@media` 断点仍用视口 px，不随变量换算。三列/多列流程按容器宽度收敛：带单元栏的页面整页宽度 100%（上限 1600×变量），1281~1600 收窄箭头与主环，≤1280 堆叠并隐藏箭头；新增学员页沿用该口径，不要在页面里另写媒体查询跳档。

## 做题界面版式约定（学员端）

- 逐题作答统一走 `KnowledgePage` 的 `quizMode` 版式：容器 1340px、`.qz-shell` 网格「主卡 + 240px 答题卡」，右栏 sticky 题号卡 + 三态图例，底部 `.qz-nav` 胶囊导航；≤1180px 单列、答题卡置顶横排。
- 尺寸基准：题卡 `padding 28/32`、圆角 18；题干 17px/1.85；选项 `min-height 58`、`padding 15/18`、文本 16px、字母标 30px；提交按钮 46px 高。
- 错题本数据分析图表统一用 `components/student/WrongBookCharts.jsx`（`WrongDonut` / `StatBars` / `WrongStats`）+ `styles/wrongBookCharts.css`，数学 `WrongBookPanel` 与英语 `EnglishWrongBookPanel` 共用；数学按知识点/题型统计，英语按单元/题型统计（题数口径，`wrongCount` 只做卡片文案）；图例与条形块条目超过 8 条时自动把尾部合并成「其他 N 项」，块内不出现滚动条，新增学科错题本直接复用该组件，不要再各写一份环形图/条形图。
- 共用 `QuestionCard`（检测/单元练习/语法练习/错题重做/练习答题）容器 1000、题干 20px/1.8/字重 500、选项 `padding 14/18` + `min-height 54`、选项文本 18px，改它即全站同步，勿在单页覆盖同名字号。
- 做题/学习页字号自第 252 节起对齐「小珈享学」参考站，回归紧凑排版（题干 18px/字重 500/行高 1.8、选项文本 17px、选项 `min-height 54`、题卡 `padding 26/32`、`min-height 440`），取消第 198 节的整体 +50% 放大；新增页面沿用当前紧凑尺度，保持海洋配色与既有元素，长应用题优先保证一屏可读、不频繁滚动。
- 即时判题（`eng-feedback` 那类结论）一律放在白卡外，用 `components/student/MascotBubble`（海豚头像 + 对话气泡）播报，卡内不再写判题文案：气泡容器固定高度、只换文案与配色，作答不会把选项往下挤。素材 `public/student-assets/dolphin-captain.webp` 由首页 `ship-start.webp` 裁出。
- 第 199 节起所有答题/练习页的白色主卡统一加 `quiz-stage` 类（`styles/quiz-stage.css`，`main.jsx` 全局引入）：宽度上限 1240px，`min-height: clamp(520px, 100vh-260px, 720px)` 保证常规题目下各页尺寸一致；内容变多时卡片跟着长高，由浏览器整体滚动，卡内禁止出现滚动条（第 201 节起改为 `min-height` 口径，取消内部滚动）。新增答题页只需给主卡加该类，宽度上限统一 1240，`KnowledgePage` 因右侧答题卡网格保持 1076。
- 数学侧学员页面自 2026-12 起与英语一致整体收敛 12%：`.study-page-wrap / .knowledge-page / .kd-wrap / .wrong-book` 在 `student.css` 统一声明 `--page-u: calc(var(--page-u-raw) * 0.88)`，保证 1366×768 等常见分辨率 100% 缩放下内容完整呈现；英语页在 `.eng-stage` 等根容器自行声明同一系数，互不影响。
- 英语页自第 253 节起整体再收敛 12%：`.eng-stage / .eng-learn-wrap / .eng-page / .eng-read-wrap / .eng-diag-wrap / .eng-ra-wrap` 局部声明 `--page-u: calc(var(--page-u-raw) * 0.88)`，只用这一处缩放 + 两侧留白，不要在各页零散改字号；`EnglishReadAloudPage.css` 读不到 `EnglishCenterPage.css`，跟读的 `--page-u` 必须在自己的 `.eng-ra-wrap` 上再声明一次。英语练习主卡把 `--quiz-stage-min` 覆盖为 `clamp(260, 100vh-440, 460)`，单词练习选项收紧到 `min-height 56`，语法/单元练习给共用 `QuestionCard` 传 `compact`（选项 46px/文本 16px/间距 8px）以贴近一屏。
- 英语套卷练习（单元练习 `EnglishUnitPracticePage` / 语法练习 `EnglishGrammarPracticePage` / 学习诊断 `EnglishDiagnosePage`）自第 270 节起统一走 `components/student/EnglishQuizLayout`：`.engq-shell` 网格「左题卡 `.engq-card` + 右答题卡 `.engq-rail`」，与数学 `qz-shell` 同构；题卡底部放「上一题 / 进度 / 下一题」，右栏题号答题卡放「交卷」按钮（诊断页题号保留 D1~D5 档位色，用 `dotStyle` 写 `--engq-dot`）。不要再把题号点放回题卡上方或在卡外单独放交卷按钮；≤1180px 单列、答题卡置底。
- 英语填空统一「透明边框 + 浅色下划线」样式：`QuestionCard` 传 `wordFill` 时，单空也按 `.practice-word-slot` 渲染（与多空一致）；数学等其它学科不传该参数，保持单输入框。套卷「已作答」判定统一用 `utils/practiceHelpers.js#isAnsweredAnswer`。
- 学习/练习类页面（`/student/study`、`knowledge`、`wrong`、`detect`、`diagnose`、`english/*`）不渲染 `sll-tabbar`，`StudentLayout` 会给 `.sll-main` 追加 `sll-main--no-tab`，把为悬浮导航预留的底部留白（`clamp(96u,9vw,150u)`）回收为 `24u`；新增隐藏导航的页面时复用该 class，别再让页面底部空出一大截。
- 掌握度五颗星自 2026-11 起统一换成 `components/common/MasteryBadge` 七档徽章（`public/student-assets/mastery/mastery-{0,20,40,60,80,100}.webp`，源图已裁棋盘格、单张约 11KB；另加 `mastery-none.webp` 灰色「未学」档，仅进度恰为 0 时使用；档位与名称唯一来源 `utils/mastery.js`：未学 0%、入门 1–19%、及格 20–39%、掌握 40–59%、熟练 60–79%、变通 80–99%、优秀 100%）：章节头徽章固定在卡片右侧、45u（≤1200px 窄栏回落 42u，不再紧跟章节名），小节行 45u（与右侧文字评级同取小节进度，避免星级按通关正确率、文字按进度两套口径）、英语学习中心 68u、单元侧栏徽章固定在按钮右侧 45u（第 277 节起由 60u 缩到 75%）、小节通关结果 128u；数学研习页与英语学习中心顶部用 `components/common/MasteryLegend` 展示七档图例（数学研习页用 `compact`，与英语中心同尺寸）；数学章节列表取消内层固定高度滚动，章节随页面整体滚动；不要再新增星星组件或用 ⭐/☆ 文本画星级。
- 数学研习页（`/student/study`）自 2026-11 起为两栏：左章节导航 400u + 中栏占满剩余（最宽 1120u），原右栏「学习助手 / AI 小鲸向导」已删除，四个快捷操作只在小节行内；`.study-center` 不设 `max-height`/内层滚动，页面整体滚动；章节名/小节名过长换行显示，不截断；学习情况统计卡 ≤1120 三列、≤760 两列。
- 英语学习中心（`/student/english`）自第 274 节起改为「常规可滚动主从布局」（不再锁屏）：`StudentLayout` 只对其下练习子页隐藏 `sll-tabbar`，中心页**保留底部导航**、也不加 `sll-fit`；hero 压成细条，`<MasteryLegend compact />` 单行细条且与 hero 之间留约 14u 间距（不贴边）；详情卡**不再显示熟练度勋章**（仅「熟练度 X%」文本）、六张入口卡 3 列 2 行。第 275 节起左单元栏改为**与右侧详情卡等高**（`EnglishCenterPage.jsx` 用 ResizeObserver 把 `.eng-aside` 的 `maxHeight` 同步为 `.eng-detail-card` 高度，仅 >760px 生效）、放不下时**在栏内滚动**（`.eng-aside-list` 加 `overflow-y:auto`），不再「自然整高/不设滚动条」。**单词通关页（`EnglishWordLearnPage`）与句式页（`EnglishSentenceLearnPage`）、语法页（`EnglishGrammarLearnPage`）均已不渲染 `EnglishUnitAside`**（单元导航统一回到学习中心，单列满宽），`EnglishUnitAside` 现仅中心页使用。阅读页（`/student/english/reading`）第 275 节起改为逐篇推进：顶部标题/回退按钮缩小、去掉多篇切换 tab、改用 `.eng-read-pager` 显示「第 X/N 篇」并在提交后给「下一篇 ›」按钮，正文/选项放大，`.eng-read-wrap` 上限放宽到 1400。单词/句式/语法三列通关版式第 275 节起堆叠断点从 ≤1280 改为 ≤900（`english-stage.css` 新增 901~1280 收紧块），901px 以上保持三列 + 两枚阶段箭头。`≤760px` 走原竖向流式布局。第 276 节起：句式页三列断点与单词页对齐（`EnglishSentenceLearnPage.css` 由 ≤1280 改 ≤900，901+ 三列并显示列间竖虚线，不再三排堆叠），单词/句式圆环整体放大（901~1280 下单词 md≈130u、lg≈148u，句式≈130u；>1280 继续放大），`.eng-ring-text` 横向内边距改 19% 让「看中文选英文」这类长题型名在环内换行、不再压到环弧；实测 901~1920 三列均无横向溢出。此前「锁屏+左栏栏内滚动」与「整页 transform 缩到 ~0.5×」两版均已废弃。
- 学员端学习/练习类页面（`/student/study`、`knowledge`、`wrong`、`detect`、`diagnose`、`english/*`）隐藏悬浮底部导航 `sll-tabbar`（`StudentLayout` 按路径前缀判断），避免压住题卡与选项；首页、档案、商城、个人中心保留。

## 数据库约定

- 两套幂等种子脚本必须同步修改：`server/rdbms/src/main/resources/scripts/init-h2.sql` 与 `init-mysql.sql`。
- 新增表用 `CREATE TABLE IF NOT EXISTS`；新增列用 `ALTER TABLE ... ADD COLUMN IF NOT EXISTS`；内置权限用 `INSERT ... WHERE NOT EXISTS` + 角色 `UPDATE` 收敛。
- `spring.sql.init.mode=always` 会在每次启动重跑 `init-h2.sql` / `init-mysql.sql`，**禁止**在其中写会覆盖业务数据的 `UPDATE`（如人教版句子中文/语法样例）；这类数据统一放 `english/*.json` 由 Seeder 幂等同步，一次性迁移 `UPDATE` 用完即删。
- 种子脚本必须「可重复执行且零报错」：静态字典/模板类种子用 `INSERT IGNORE INTO`（H2 MySQL 模式已支持），不要依赖 `continue-on-error` 吞异常——那会连带吞掉真实错误并产生数万行错误日志。`t_english_word` 等带 NOT EXISTS 守卫的种子，守卫条件只放稳定列（version/grade/term/unit/spell），**禁止**加入 `section` 这类会被 Seeder 改写的可变列，否则改名后守卫失配、二次启动报唯一键冲突。
- 英语按单元高频查询的索引：`t_english_word(version,grade,term,unit,spell)`=`idx_english_word_unit`、`t_english_grammar(version,grade,term,unit)`=`idx_english_grammar_unit`、`t_english_sentence(version,grade,term,unit,sort)`=`idx_english_sentence_unit`，两份脚本都要登记，新增按单元取词/取语法/取句的查询沿用。
- 启动幂等：`english/scenario-packs.json` 每个情景的 `words` 必须已包含本段全部 `answers` 空位答案词（大小写不敏感去重），否则 `EnglishPackDataFixSeeder` 每次启动都会「规整 18 个情景」、`EnglishScenarioSeeder` 再「更新 18 个单元」，两次写库互相抵消；`english/grammar-examples.json` 同理必须与库内四列一致，改完 JSON 若日志仍报「更新 N 条」说明有 init 脚本 `UPDATE` 在覆盖，先删该 `UPDATE`。
- MyBatis `log-impl` 在 preview/pro 环境用 `Slf4jImpl`（`StdOutImpl` 会把每次启动的 1.4 万条种子 SQL 全打到标准输出，单次 20MB+）。
- 业务表统一审计列：`id / create_at / create_by / update_at / update_by / is_deleted`，实体继承 `BaseModel`。
- 新增权限点必须同时在 `shared/.../constant/PermissionConsts.java` 与两份脚本登记。
- 知识点关系图谱（前置关系）：边表 `t_knowledge_edge`（`from_id/to_id/relation default 'prereq'/strength 1=必须 2=建议/note`，唯一键 `uk_knowledge_edge(from_id,to_id,relation)`，`idx` 建在 from/to），方向语义「A→B = 学 B 前先完成 A」，表中不冗余存学科/章节/年级，读时联表 `t_knowledge_point→t_section→t_chapter` 取。逻辑删除行仍占唯一键，保存同一三元组必须先 `KnowledgeEdgeMapper.selectAny`（含软删）命中旧行再 `revive`（显式 `is_deleted=0`），否则插入撞唯一键；写边先校验端点/同科/禁自环，再对前置子图做 DFS 三色环检测，成环抛 `ValidationException` 由 `@Transactional` 回滚。编辑入口只在主站后台 `/knowledge/graph`（`pages/knowledge/KnowledgeGraphPage.jsx`，自绘分层 SVG DAG、宽度自适应，权限 `knowledge:graph:view/edit`）；学员端 `StudyPage` 选中小节时调 `GET /knowledge-graph/section-prerequisites?sectionId=` 渲染前置卡（掌握度 ≥60 判已掌握，只提示不拦截，接口失败静默降级）；教研平台只读，走开放契约 `GET /open/research/v1/knowledge/subjects` 与 `/knowledge/graph`（`assertToken`，前端经 `ResearchGraphClient` 代理，编辑仍在主站）。
- H2 快照流程：主站停止后端 → `server/db-export.sh` → 提交 `server/db-snapshot/wisestar.sql`；教研平台停止后端 → `research-platform/server/db-export.sh` → 提交 `research-platform/server/db-snapshot/wisestar_research.sql`。MySQL 数据包分别用 `db-export-mysql.sh` 生成。H2 文件库为单进程独占，禁止启用 `AUTO_SERVER`。
- 教研平台使用独立库，两份幂等脚本在 `research-platform/server/src/main/resources/db/init-h2.sql` 与 `init-mysql.sql`，同样必须同步修改；生产 `mysql < init-mysql.sql` 后用 `--spring.profiles.active=mysql` 启动。

## 代码约定（详见 docs/开发规范.md）

- 统一响应 `{code, data, message}`（成功 code=200）；分页 `{total, list, current, pageSize}`。
- Controller 只做校验与编排，业务写在 `ServiceImpl`，`Request → Model → View` 转换走 MapStruct。
- 鉴权：功能级 `@PreAuthorize("hasAuthority('模块:动作')")`；数据级 `@EnableDataPerm` / `CampusScopeService`。
- 日志统一用 `@Slf4j` 的 `log`，禁止 `System.out` 与 `printStackTrace`。
- 前端所有 HTTP 调用经 `src/api/request.js`，响应已由拦截器解包。

## 提交约定

- 只在 `main`；提交前逐文件 `git add <file>`（禁止 `git add -A` / `git add .`）。
- 提交信息格式：`<type>(<scope>): <中文描述>`，type ∈ `feat|fix|chore|refactor|style|docs|test`。
- `commit` 与 `push` 前需与用户确认；push 不带 `-o merge_request.*`。

## 会话收尾与交接

- 每次会话结束前（或交接给下一次对话前），按 `docs/会话收尾与交接清单.md` 执行：核对文档最新 → 构建/lint/提交/push 使主线最新 → 停后端导出 H2 快照并提交 → 重启预览自检。
- 数据库跨会话迁移依赖该清单第 3 步：主站 `server/db-export.sh` 导出 `server/db-snapshot/wisestar.sql`，教研平台 `research-platform/server/db-export.sh` 导出 `research-platform/server/db-snapshot/wisestar_research.sql`，两者都提交；新环境分别由两个 `start-preview.sh` 自动恢复。

## 文档

- 规范：`docs/开发规范.md`
- 现状：`docs/项目结构梳理.md`、`docs/项目词典*.md`
- 过程记录：`docs/开发维护日志.md`；文档索引：`docs/README.md`
- 教研平台：`research-platform/README.md`、`research-platform/AGENTS.md`、`.monkeycode/specs/2026-11-23-teaching-research-platform-v2/`
- 收尾与交接：`docs/会话收尾与交接清单.md`
- 变更结构/接口/权限后，同步更新对应词典与日志。
