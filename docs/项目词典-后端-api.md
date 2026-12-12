# 项目词典 · 后端 api（HTTP 接口层：Controller / 启动类 / 全局配置）

> 本文件由源码清单自动生成后再人工校订，颗粒度到「每个类 + 每个公开方法」。
> 阅读方式：`归属` 段给出模块与包路径；`说明` 段取自类级 Javadoc；`方法` 段逐个列出公开/受保护方法（含 Javadoc 首句）。
>
> 归属规则：模块（Maven module）= 顶层归属；包（package）= 二级归属。
> 相关规则：`注解` 表示框架角色，`注入/字段` 表示直接依赖（协作方）。
> 本文件仅描述代码事实，未收录任何密钥；配置项中的 token 均为占位符。

---
### `api/src/main/java/cn/wisestar/server/SurveyServerApplication.java`
- 包: `cn.wisestar.server`
- 类型: `class SurveyServerApplication`
- 注解: @SpringBootApplication, @EnableConfigurationProperties
- **类说明**：
  AI 自习室系统（wisestar）后端服务启动类（SurveyServerApplication）。
  **所属模块**：api 模块（Web 应用模块，是整个后端唯一可运行的 Spring Boot 启动入口， 它同时依赖 rdbms、shared、ai 等模块，Maven 依赖会将这些模块的类都纳入 classpath）。

  **类职责**：

  - 作为 Spring Boot 应用的启动类，main 方法入口；
  - 声明组件扫描范围：@SpringBootApplication 默认扫描 cn.wisestar.server 包及其子包， 因此 api（cn.wisestar.server.api）、shared、rdbms、ai（cn.wisestar.server.ai）各模块 中的 @RestController / @Service / @Component 等都会被装配进 Spring 容器；
  - 通过 @EnableConfigurationProperties 开启配置属性类的绑定 （配合核心包中的 @ConfigurationProperties 类，如 api.prefix 等自定义配置）。

  **被谁调用**：由运维/部署脚本或 IDE 以 `java -jar survey-server.jar` / `mvn spring-boot:run` 方式启动； 支持在启动命令中传入额外参数以触发数据库初始化（见 main 方法说明）。

  **依赖的服务**：启动阶段依赖 core 工具类 DatabaseInitHelper（cn.wisestar.server.core.uitls 包，用于快速建库/初始化数据）。 运行期依赖 Spring Boot 全家桶（web/undertow、security、mybatis 等，由各模块 pom 引入）。
- 方法:
  - `public static void main(String[] args)`
    应用启动入口。
    **功能**：启动 Spring Boot 应用。特殊逻辑——如果 JVM 启动参数 args 非空， 则先调用 DatabaseInitHelper#init(String[]) 执行一次快速的数据库初始化操作 （例如初始化/升级数据库表结构、写入种子数据等，具体动作由该工具类实现决定）， 然后再通过 SpringApplication#run(Class, String...) 正式启动 Spring 容器。

    **请求/数据流**：本方法不处理 HTTP 请求，仅负责进程启动： JVM 启动参数 → 判断是否执行数据库初始化 → SpringApplication.run 装载所有 Bean → 内嵌 Undertow 容器监听端口 → 接受来自 api 模块各 Controller 的 HTTP 请求。

    **异常**：若数据库不可用、配置错误或端口被占用，启动过程会抛出异常并终止进程。

### `api/src/main/java/cn/wisestar/server/EnglishTtsPregenerateRunner.java`
- 包: `cn.wisestar.server`
- 类型: `class EnglishTtsPregenerateRunner`
- 注解: @Component, @RequiredArgsConstructor, @ConditionalOnProperty(name = "english.tts.pregenerate.enabled", havingValue = "true")
- **类说明**：
  英语课程音频预生成命令行入口（`ApplicationRunner`）。由 `server/tts-pregenerate.sh` 以 `-Denglish.tts.pregenerate.enabled=true` 和 `-Dspring.main.web-application-type=none` 触发，启动 Spring 容器后执行一次全量补齐，跑完主动关闭上下文并以退出码结束进程；不监听 HTTP 端口。
- 注入/字段:
  - `EnglishTtsPregenerateService pregenerateService`
  - `ConfigurableApplicationContext context`
- 方法:
  - `public void run(ApplicationArguments args)`
    执行预生成、逐来源打印统计并退出；失败数大于 0 返回 2，异常返回 1，正常返回 0。

### `api/src/main/java/cn/wisestar/server/api/ArchiveApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class ArchiveApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  学员档案接口。
  **所属模块**：api 模块（Web 接口层）。

  **路径前缀**：`${api.prefix}/student/archive`（api.prefix 通常为 /api）。

  **被谁调用**：管理端学员档案页（学员列表行内「档案」入口，student:archive[:edit]）、 学员端「我的学习档案」页（/student/archive）。

  **数据权限**：管理端读写需 student:archive / student:archive:edit；学员端 /my 仅返回当前 登录学员本人档案（isAuthenticated）。

  **依赖的服务**：注入 StudentArchiveService（档案主体）、DetectionService（管理端检测历史）与 GrowthArchiveService（管理端学习轨迹/成长对比/成长报告）；后两者支撑"精准破弱模型（WPB）+ 学员成长档案"在管理端的学员维度入口。
- 方法:
  - `public StudentArchiveView detail(@RequestParam String studentId, @RequestParam(required = false) String semester)`
    学员档案详情（含初始快照、薄弱点、上课记录、当日情况）。权限 hasAuthority('student:archive')。
  - `public StudentArchiveOverviewView overview(@RequestParam String studentId)`
    档案概览（学员列表入口角标：是否建档、薄弱点/记录数、报告状态）。权限 hasAuthority('student:archive')。
  - `public StudentArchiveView save(@RequestBody StudentArchiveSaveRequest request)`
    保存档案（目标规划表/承诺书/学期报告/状态）。权限 hasAuthority('student:archive:edit')。
  - `public ArchiveRecordDraftView draft(@RequestParam String studentId, @RequestParam(required = false) String date)`
    生成上课记录自动草稿（拉取当日学习数据与薄弱/强化知识点）。权限 hasAuthority('student:archive:edit')。
  - `public StudentArchiveRecordView saveRecord(@RequestBody StudentArchiveRecordRequest request)`
    保存上课记录（新增/更新，档案不存在时自动建档）。权限 hasAuthority('student:archive:edit')。
  - `public void deleteRecord(@RequestParam String id)`
    删除上课记录（逻辑删除）。权限 hasAuthority('student:archive:edit')。
  - `public StudentArchiveView generateReport(@RequestParam String studentId, @RequestParam(required = false) String semester)`
    生成学期报告（AI 可用时润色，否则规则模板）。权限 hasAuthority('student:archive:edit')。
  - `public StudentArchiveView myArchive()`
    我的档案（学员端只读，返回当前登录学员本人本学期档案）。
  - `public List<DetectRecordView> detectHistory(@RequestParam String studentId, @RequestParam(required = false) String subjectId, @RequestParam(required = false) String semester)`
    指定学员检测历史（管理端）。权限 hasAuthority('student:archive')。
  - `public List<GrowthDailyView> timeline(@RequestParam String studentId, @RequestParam(required = false) String subjectId, @RequestParam(required = false) String from, @RequestParam(required = false) String to)`
    指定学员每日学习轨迹（管理端，按天聚合为一句叙述）。权限 hasAuthority('student:archive')。
  - `public GrowthCompareView compare(@RequestParam String studentId, @RequestParam(required = false) String subjectId, @RequestParam(required = false) String semester)`
    指定学员成长对比（管理端）。权限 hasAuthority('student:archive')。
  - `public GrowthReportView generateGrowthReport(@RequestBody GrowthReportRequest request)`
    生成指定学员成长报告（管理端）。权限 hasAuthority('student:archive:edit')。
  - `public GrowthReportView growthReport(@RequestParam String studentId, @RequestParam(required = false) String subjectId, @RequestParam(required = false) String semester)`
    读取指定学员成长报告（管理端）。权限 hasAuthority('student:archive')。

### `api/src/main/java/cn/wisestar/server/api/CampusApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class CampusApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  校区管理接口（行政管理-校区管理）。
  **所属模块**：api 模块（Web 接口层）。

  **路径前缀**：`${api.prefix`/system/campus}（api.prefix 通常为 /api）。

  **被谁调用**：校区管理页 /admin/campus、学员管理页校区下拉、系统用户管理页校区多选。

  **数据权限**：列表与下拉按当前账号校区数据权限范围返回（校长/教务/学管师仅见自己 绑定校区）；写操作（create/update/delete）当前仅管理员内置角色拥有。
- 方法:
  - `public List<CampusView> listCampuses()`
    校区管理列表（含引用学员数/绑定角色员工数统计，受当前账号校区数据权限约束）。
  - `public List<CampusView> campusOptions(@RequestParam(defaultValue = "false") boolean includeDisabled)`
    校区下拉数据源（供学员表单/用户管理校区字段使用）。
  - `public void createCampus(@RequestBody CampusRequest request)`
    新增校区。
  - `public void updateCampus(@RequestBody CampusRequest request)`
    更新校区（改名同事务同步学员引用）。
  - `public void deleteCampus(@RequestBody CampusRequest request)`
    删除校区（仅零引用可删）。

### `api/src/main/java/cn/wisestar/server/api/ChapterApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class ChapterApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  章节管理接口（知识管理板块二级维度）。
  **定位**：管理端「知识管理 → 章节」页面数据源——章节 CRUD； 章节挂载于学科下（subjectId），列表按学科过滤，供顶部下拉二级联动使用； 章节题库经 t_chapter_repo 从题库管理（t_repo）绑定。
- 方法:
  - `public List<ChapterView> listChapters(ChapterRequest query)`
    章节列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/chapter/list（如 /api/chapter/list）。

    **请求参数**：ChapterRequest（Query 参数：subjectId 可选， 不传返回全部章节）。

    **功能**：返回章节列表（sort 升序），每项含该章节下的小节数 sectionCount 与已绑定题库数 repoCount。

    **返回值结构**：ChapterView 列表。
  - `public void exportChapters(ChapterRequest query)`
    导出章节列表为 Excel（附件下载）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/chapter/export （如 /api/chapter/export?subjectId=&grade=&term=&version=）。

    **功能**：导出 xlsx 文件，列结构：章节名称/年级/学期/版本/小节数/练习数； 过滤条件与 #listChapters(ChapterRequest) 一致（subjectId/grade/term/version 可选）。

    **权限**：hasAuthority('knowledge:list')。
  - `public String addChapter(@RequestBody ChapterRequest request)`
    新增章节。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/chapter/create（如 /api/chapter/create）。

    **请求参数**：ChapterRequest（@RequestBody JSON： subjectId/name/grade/term/version；icon/sort 由系统默认维护，可不传）。

    **返回值结构**：新章节 id（String）。
  - `public ImportResultView importChapters(ChapterImportRequest request)`
    批量导入章节（multipart 表单：subjectId + file）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/chapter/import （如 /api/chapter/import）。

    **功能**：解析 Excel（列：学科名/章节名称/年级(选填)/学期(选填)/版本(选填)， 首行为表头跳过），按「学科名+章节名」去重后批量写入 t_chapter； 图标与排序由系统默认维护（图标 📖、排序追加至学科末尾）。

    **权限**：hasAuthority('knowledge:create')。
  - `public void updateChapter(@RequestBody ChapterRequest request)`
    更新章节。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/chapter/update（如 /api/chapter/update）。
  - `public void deleteChapter(@RequestBody ChapterRequest request)`
    删除章节（级联逻辑删除其下小节、知识点及题库绑定）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/chapter/delete（如 /api/chapter/delete）。
  - `public void saveRepos(@RequestBody ChapterRepoRequest request)`
    保存章节-题库绑定（已停用）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/chapter/repos （如 /api/chapter/repos）。

    **功能**：练习仅支持绑定到小节，章节不支持直接绑定练习。历史章节绑定数据 已展开迁移到其下小节，本接口不再接受写入，一律返回业务错误。前端章节级 「绑定练习」入口已移除（绑定入口在小节管理 / 习题列表的小节层级）。

    **请求参数**：ChapterRepoRequest（@RequestBody JSON： chapterId + repoIds[]）。
  - `public List<RepoView> listRepos(@RequestParam("chapterId") String chapterId)`
    查询章节已绑定的题库列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/chapter/repos （如 /api/chapter/repos?chapterId=xxx）。

    **功能**：章节不再支持直接绑定题库，表数据已清空，本接口始终返回空列表 （仅保留供兼容读取）。练习绑定关系请查询小节 /api/section/repos。

    **返回值结构**：RepoView 列表。

### `api/src/main/java/cn/wisestar/server/api/DashboardApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class DashboardApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  数据看板接口（DashboardApi）。
  **所属模块**：api 模块（Web 接口层，Spring MVC REST Controller）。

  **类职责**：提供数据看板/统计图表的数据查询接口——当前仅包含看板列表查询 （按条件返回一组统计卡片/图表数据，如答卷量趋势、题目完成度等）。

  **请求路径前缀**：类级路径为 `${api.prefix`/dashboard}（api.prefix 通常为 /api）， 当前方法路径为 ${api.prefix}/dashboard/list。

  **被谁调用**：前端管理后台"数据看板"页面（需登录，是否要求权限点由全局安全规则控制）。

  **依赖的服务**：注入 DashboardService（shared 模块接口，rdbms 模块实现）—— 负责从答卷/项目/题目等表聚合统计看板数据。

  **数据流**：前端 GET /api/dashboard/list?projectId=xxx → 本类 listDashboard(DashboardQuery) → DashboardService#listDashboard → rdbms 实现 → 多个 Mapper 聚合统计 → List → JSON。
- 方法:
  - `public List<DashboardView> listDashboard(DashboardQuery query)`
    获取数据看板列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/dashboard/list（如 /api/dashboard/list）。

    **功能**：按查询条件返回一组看板统计项（每项为一个统计视图：指标名称、 数值、趋势数据等），供前端看板页面渲染图表。

    **请求参数**：DashboardQuery（GET 查询参数）——统计范围条件 （如项目 id、时间范围、统计类型等）。

    **返回值结构**：`List`（看板统计视图列表）。

    **权限**：@PreAuthorize("hasAuthority('home')")。

    **调用的下层 Service**：DashboardService#listDashboard(DashboardQuery)。

### `api/src/main/java/cn/wisestar/server/api/DetectionApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class DetectionApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  学员端知识点检测接口（DetectionApi）。
  **所属模块**：api 模块（Web 接口层，Spring MVC REST Controller）。

  **类职责**：为学员提供"知识点检测"能力——先按学科/年级/册别拉取可选单元及题量，再按勾选的单元、题量、难度、题型自动组卷（剥离答案与解析），最后交卷并生成按单元/知识点聚合的薄弱点诊断报告。检测为诊断性质，不发放学习币/积分，也不写入练习记录。

  **请求路径前缀**：类级路径为 `${api.prefix}/student/detect`（api.prefix 通常为 /api）。

  **被谁调用**：前端学员端首页"知识点检测"入口 → `/student/detect` 页面（`KnowledgeDetectPage`），以及英语单元练习入口。

  **依赖的服务**：注入 DetectionService（shared 模块接口，rdbms 模块实现）——负责单元统计、组卷取题、判分与报告聚合。

  **权限**：四个方法均为 `@PreAuthorize("isAuthenticated()")`（登录即可，不设功能级权限点）。
- 方法:
  - `public List<DetectUnitView> units(String subjectId, String grade, String term)`
    检测可选单元列表（带可用题量）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/detect/units?subjectId=&grade=&term=。

    **功能**：按学科 + 年级 + 册别返回可检测单元及其可用题量；`grade`/`term` 为空时不作该维度过滤。

    **请求参数**：subjectId（必填）、grade（可空）、term（可空，服务端归一化比较上/下）。

    **返回值结构**：`List<DetectUnitView>`（id/name/grade/term/questionCount）。
  - `public List<StudentQuestionView> generate(DetectGenerateRequest request)`
    自动组卷并剥离答案/解析。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/student/detect/generate。

    **功能**：按学科、年级、册别、章节、题量、难度、题型筛题随机组卷，返回的题目已移除 `examCorrectAnswer`/`examAnalysis`。

    **请求参数**：DetectGenerateRequest（subjectId/grade/term/chapterIds/questionCount/difficulty/types）。

    **返回值结构**：`List<StudentQuestionView>`（无答案）。

    **调用的下层 Service**：DetectionService#generate(DetectGenerateRequest)。
  - `public DetectReportView submit(DetectSubmitRequest request)`
    交卷并生成薄弱点诊断报告。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/student/detect/submit。

    **功能**：逐题判分（复用 AnswerJudgeUtil），按单元与知识点标签聚合出薄弱点，返回总题数/正确数/正确率/单元统计/薄弱点/逐题详情；不落库、不发奖励。

    **请求参数**：DetectSubmitRequest（items：[{questionId, answer}]）。

    **返回值结构**：`DetectReportView`（total/correct/accuracy/chapterStats/weakPoints/details）。

    **调用的下层 Service**：DetectionService#submit(DetectSubmitRequest)。
  - `public List<DetectRecordView> history(String studentId, String subjectId, String semester)`
    检测历史查询（按时间倒序）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/detect/history?studentId=&subjectId=&semester=。

    **功能**：返回检测记录（按时间倒序）；管理端传入 studentId 时查询指定学员，学员端不传则查当前登录学员本人；`subjectId`/`semester` 为空时不作该维度过滤。

    **请求参数**：studentId（可空，管理端指定学员）、subjectId（可空）、semester（可空）。

    **返回值结构**：`List<DetectRecordView>`（检测记录视图列表）。

    **调用的下层 Service**：DetectionService#history(String, String, String)。

    **权限**：isAuthenticated()。

### `api/src/main/java/cn/wisestar/server/api/EnglishAiPackApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishAiPackApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  AI 单元内容包接口（后台管理端：AI 生成整套单元学习内容）。
- 方法:
  - `public PaginationResponse<EnglishAiPackView> list(EnglishAiPackQuery query)`
    内容包分页列表（不含 content 正文）。
  - `public EnglishAiPackView detail(@RequestParam String id)`
    内容包详情（含 content 正文）。
  - `public EnglishAiPackView generate( @RequestParam String version, @RequestParam String grade, @RequestParam String unit, @RequestParam(required = false) String topic)`
    调用大模型生成整套单元内容（预览，不落库）。
  - `public EnglishAiPackView save(@RequestBody EnglishAiPackView pack)`
    保存内容包（同 版本+年级+单元 覆盖更新）。
  - `public PackSyncResult sync(@RequestParam String id)`
    将内容包同步到词库与语法库。
  - `public void delete(@RequestParam String id)`
    删除内容包。

### `api/src/main/java/cn/wisestar/server/api/EnglishExplainApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishExplainApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  英语阅读/完形解析增强接口（类级路径 `${api.prefix}/english/ai`，权限复用 `english:word:ai`）。用于离线批量重写解析，正文、选项与答案保持不变。
- 注入/字段:
  - `EnglishExplainService explainService`
- 方法:
  - `public List<String> explain(@RequestBody EnglishExplainEnrichRequest request)`
    按题目顺序返回与题目等长的详细中文解析；只更新解析字段，条数不符由服务层抛校验异常供脚本重试。

### `api/src/main/java/cn/wisestar/server/api/EnglishReadAloudApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishReadAloudApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  英语课文跟读后台维护接口（类级路径 `${api.prefix}/english/read-aloud`，权限复用 `english:word:ai`）；学员端读取仍走 `EnglishStudentApi#readAloud`，两者共用 `t_english_read_aloud`。
- 方法:
  - `public PaginationResponse<EnglishReadAloudAdminView> list(EnglishReadAloudQuery query)`
    按版本/年级/册别/单元/标题关键字分页，列表含句数摘要、不含逐句 JSON。
  - `public EnglishReadAloudAdminView detail(@RequestParam String id)`
    单篇详情（含 `content` 逐句中英文 JSON）。
  - `public EnglishReadAloudAdminView save(@RequestBody EnglishReadAloudSaveRequest request)`
    新增/更新篇章；校验同单元标题唯一、逐句 JSON 合法且至少一句有效英文，`sort` 为空时追加到单元末尾。
  - `public void delete(@RequestParam String id)`
    逻辑删除篇章（Seeder 不再回填）。

### `api/src/main/java/cn/wisestar/server/api/EnglishScenarioPackApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishScenarioPackApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  英语单元「情景练习固化」内容包接口（后台管理端：分组调用 AI 预生成单词/句式情景并固化，阅读/完形可单独生成或人工编辑）。
- 方法:
  - `public EnglishScenarioPackView generate(@RequestParam String version, @RequestParam String grade, @RequestParam String term, @RequestParam String unit)`
    按单元分组调用 AI 生成情景内容包预览（不落库）。
  - `public EnglishScenarioPackView save(@RequestBody EnglishScenarioPackView pack)`
    保存情景内容包（同 版本+年级+册别+单元 覆盖更新）；四列内容传 `null` 表示不改动、传空串表示清空，阅读/完形清空后保留空串避免 Seeder 回填。
  - `public List<EnglishReadingView> generateReading(@RequestParam String version, @RequestParam String grade, @RequestParam String term, @RequestParam String unit, @RequestParam(defaultValue = "5") int count)`
    批量生成该单元阅读理解（每篇 4 题），整体覆盖固化到单元内容包；用于初中阅读按「5 篇 × 4 题」口径批量补齐。
  - `public List<EnglishClozeView> generateCloze(@RequestParam String version, @RequestParam String grade, @RequestParam String term, @RequestParam String unit, @RequestParam(defaultValue = "2") int count)`
    批量生成该单元完形填空（每篇 15 空），整体覆盖固化到单元内容包。
  - `public PaginationResponse<EnglishScenarioPackView> list(EnglishScenarioPackQuery query)`
    情景内容包分页列表（不含正文，`contentType=reading|cloze` 可只列有对应内容的包，下发各内容篇数摘要）。
  - `public EnglishScenarioPackView detail(@RequestParam String id)`
    情景内容包详情（含正文）。
  - `public void delete(@RequestParam String id)`
    删除情景内容包（逻辑删除）。
  - `public List<String> units(@RequestParam String version, @RequestParam String grade, @RequestParam String term)`
    该册下存在单词或句式的单元列表（用于整册批量生成）。

### `api/src/main/java/cn/wisestar/server/api/EnglishSentenceApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishSentenceApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  英语句库接口（后台管理端）。
- 方法:
  - `public PaginationResponse<EnglishSentenceView> list(EnglishSentenceQuery query)`
    句子分页列表。
  - `public void save(@RequestBody EnglishSentenceView view)`
    新增/更新句子。
  - `public void delete(@RequestParam String id)`
    删除句子。
  - `public ImportResult importSentences(@RequestParam MultipartFile file)`
    批量导入句子（Excel）。

### `api/src/main/java/cn/wisestar/server/api/EnglishSentencePackApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishSentencePackApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  英语单元「句子练习固化」内容包接口（后台管理端：分组调用 AI 预生成多题型句子练习并固化）。类级路径 `${api.prefix}/english/sentence-pack`，权限复用 `english:word:ai`。
- 方法:
  - `public EnglishSentencePackView generate(@RequestParam String version, @RequestParam String grade, @RequestParam String term, @RequestParam String unit)`
    按单元分组调用 AI 生成句子练习内容包预览（不落库）。
  - `public EnglishSentencePackView save(@RequestBody EnglishSentencePackView pack)`
    保存句子练习内容包（同 版本+年级+册别+单元 覆盖更新）。
  - `public PaginationResponse<EnglishSentencePackView> list(EnglishSentencePackQuery query)`
    句子练习内容包分页列表（不含正文）。
  - `public EnglishSentencePackView detail(@RequestParam String id)`
    句子练习内容包详情（含正文）。
  - `public void delete(@RequestParam String id)`
    删除句子练习内容包（逻辑删除）。
  - `public List<String> units(@RequestParam String version, @RequestParam String grade, @RequestParam String term)`
    该册下存在重点句子的单元列表（用于整册批量生成）。

### `api/src/main/java/cn/wisestar/server/api/EnglishStudentApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishStudentApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  英语学员学习接口（学生端学习中心）。
- 方法:
  - `public List<EnglishUnitProgressView> units(@RequestParam(required = false) String version, @RequestParam(required = false) String grade, @RequestParam(required = false) String term)`
    单元列表 + 学习进度（含综合熟练度 mastery）。
  - `public List<EnglishSentenceView> sentences(@RequestParam(required = false) String version, @RequestParam(required = false) String grade, @RequestParam(required = false) String term, @RequestParam(required = false) String unit)`
    单元句子列表（含熟练度）。
  - `public List<EnglishGrammarView> grammars(@RequestParam(required = false) String version, @RequestParam(required = false) String grade, @RequestParam(required = false) String term, @RequestParam(required = false) String unit)`
    单元重点语法列表（含掌握度，按 sort + id 升序）。
  - `public void recordGrammar(@RequestBody Map<String, Object> request)`
    记录语法作答（{grammarId, correct}），回写熟练度与复习调度。
  - `public List<StudentQuestionView> unitPaper(@RequestBody EnglishUnitPaperRequest request)`
    英语单元练习组卷：按标签知识点分组、D1→D3 递进取题，缺档用最近难度补位（内容包阶梯卷，剥离答案）。
  - `public DetectReportView submitUnitPaper(@RequestBody EnglishUnitPaperSubmitRequest request)`
    英语单元练习交卷：按内容键回读句子包/情景包判分，生成诊断报告并按「单元·模块」入账。
  - `public List<EnglishSentenceView> studySentences(@RequestParam(defaultValue = "10") Integer limit)`
    待学习/复习句子。
  - `public void recordSentence(@RequestBody Map<String, Object> request)`
    记录句子作答（{sentenceId, correct}）。
  - `public List<ReviewSessionView> review(@RequestParam(defaultValue = "20") Integer limit)`
    智能复习会话（单词 + 句子混合队列）。
  - `public List<EnglishScenarioView> scenarios(@RequestParam(required = false) String version, @RequestParam(required = false) String grade, @RequestParam(required = false) String term, @RequestParam(required = false) String unit, @RequestParam(required = false) String section)`
    情景对话练习：读取管理端固化的单词情景对话（按分组顺序展平，未固化返回空列表，不触发 AI）；传 `section` 时只返回考到该小节单词的情景，供单词分部分学习按小节隔离练习。
  - `public List<EnglishPatternScenarioView> patternScenarios(@RequestParam(required = false) String version, @RequestParam(required = false) String grade, @RequestParam(required = false) String term, @RequestParam(required = false) String unit)`
    重点句式情景练习：读取管理端固化的句式情景（未固化返回空列表，不触发 AI）。
  - `public List<EnglishSentenceExercise> sentenceExercises(@RequestParam(required = false) String version, @RequestParam(required = false) String grade, @RequestParam(required = false) String term, @RequestParam(required = false) String unit, @RequestParam(defaultValue = "practice") String stage)`
    单元句子题：按 `stage=practice|learn` 读取管理端固化的多题型练习或学习题（连词成句/句子默写/句子选择/单词填空，未固化返回空列表，不触发 AI）。
  - `public StudentPreviewCompleteView session(@RequestBody Map<String, Object> request)`
    记录学习会话（{type, durationSeconds, correctCount}），返回学习币/积分奖励结算结果。
  - `public void recordScenario(@RequestBody Map<String, Object> request)`
    记录情景练习结果（{version, grade, term, unit, module, correct, total}），按整组正确率纳入「单元·模块」掌握度与薄弱点。
  - `public List<EnglishWrongQuestionView> wrongQuestions(@RequestParam(required = false) Integer limit)`
    英语复习错题（检测记录聚合并剔除已消灭题，题目快照已剥离答案；`limit` 可选）。
  - `public StudentQuestionView wrongQuestion(@RequestParam String questionId)`
    取单道英语错题的重做用题目（含标准答案，仅本人错题可读）。
  - `public StudentWrongRedoView wrongRedo(@RequestBody StudentWrongRedoRequest request)`
    英语错题重做（答对即消灭，幂等落库）。

### `api/src/main/java/cn/wisestar/server/api/EnglishUnitApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishUnitApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  英语单元目录接口（后台管理端）。
- 方法:
  - `public PaginationResponse<EnglishUnitView> list(EnglishUnitQuery query)`
    单元分页列表。
  - `public void save(@RequestBody EnglishUnitView view)`
    新增/更新单元。
  - `public void delete(@RequestParam String id)`
    删除单元。

### `api/src/main/java/cn/wisestar/server/api/EnglishGrammarApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishGrammarApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  英语语法管理接口（后台管理端，类级路径 `${api.prefix}/english/grammar`）。
- 方法:
  - `public PaginationResponse<EnglishGrammarView> list(EnglishGrammarQuery query)`
    语法分页列表（`english:grammar:list`）。
  - `public void save(@RequestBody EnglishGrammarView view)`
    新增/更新语法（`english:grammar:create` 或 `english:grammar:update`）。
  - `public void delete(@RequestParam String id)`
    删除语法（`english:grammar:delete`）。

### `api/src/main/java/cn/wisestar/server/api/EnglishPaperApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishPaperApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  英语错题针对性组卷接口（后台管理端，类级路径 `${api.prefix}/english/paper`）。
- 方法:
  - `public List<EnglishPaperStudentView> students(@RequestParam(required = false) String keyword)`
    按学号/姓名搜索学员（`template:list`）。
  - `public EnglishPaperView wrong(@RequestBody EnglishPaperRequest request)`
    按学员未消灭错题组卷，阅读/完形整篇输出（`template:list`）。

### `api/src/main/java/cn/wisestar/server/api/EnglishSectionApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishSectionApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  英语小节管理接口（后台管理端，类级路径 `${api.prefix}/english/section`）。
- 方法:
  - `public PaginationResponse<EnglishSectionView> list(EnglishSectionQuery query)`
    小节分页列表（`english:section:list`）。
  - `public void save(@RequestBody EnglishSectionView view)`
    新增/更新小节（`english:section:create` 或 `english:section:update`）。
  - `public void delete(@RequestParam String id)`
    删除小节（`english:section:delete`）。

### `api/src/main/java/cn/wisestar/server/api/EnglishWordImageApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishWordImageApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  英语单词配图接口（后台管理端，类级路径 `${api.prefix}/english/word-image`；全部方法要求 `english:word:update`）。
- 方法:
  - `public List<WordImageCandidateView> candidates(@RequestBody Map<String, Object> request)`
    批量抓取候选配图（只读，不落库）。
  - `public WordImageView confirm(@RequestBody Map<String, String> request)`
    确认候选图并下载入库（`{wordId, imageUrl}`）。
  - `public WordImageView upload(@RequestParam String wordId, @RequestParam MultipartFile file)`
    手动上传图片入库（multipart）。
  - `public ImportResult autoFill(@RequestBody(required = false) Map<String, String> request)`
    按版本/年级/册别/单元批量自动补图。

### `api/src/main/java/cn/wisestar/server/api/EnglishWordAiApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishWordAiApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  英语单词 AI 生成接口。
- 方法:
  - `public void generateContent(@RequestParam String id)`
    为单个单词生成 AI 内容（图片/音频/例句）。
  - `public ImportResult batchGenerate(@RequestBody Map<String, Object> request)`
    批量为单词生成 AI 内容。
  - `public ImportResult generateByCondition( @RequestParam(required = false) String version, @RequestParam(required = false) String grade, @RequestParam(required = false) String unit )`
    按条件批量生成 AI 内容（版本/年级/单元）。

### `api/src/main/java/cn/wisestar/server/api/EnglishWordApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishWordApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  英语单词列表接口（学生端学习接口见 EnglishWordStudentApi）。
- 方法:
  - `public cn.wisestar.server.core.common.PaginationResponse<EnglishWordView> listWords(EnglishWordQuery query)`
    单词列表（按版本/年级/单元筛选）。

### `api/src/main/java/cn/wisestar/server/api/EnglishWordManagerApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishWordManagerApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  英语单词管理接口（后台管理端）。
- 方法:
  - `public cn.wisestar.server.core.common.PaginationResponse<EnglishWordView> listWords(EnglishWordQuery query)`
    单词列表（按版本/年级/单元筛选）。
  - `public EnglishWordView detail(@RequestParam String id)`
    单词详情。
  - `public void createWord(@RequestBody EnglishWordView word)`
    新增单词。
  - `public void updateWord(@RequestBody EnglishWordView word)`
    编辑单词。
  - `public void deleteWord(@RequestParam String id)`
    删除单词。
  - `public cn.wisestar.server.domain.dto.english.ImportResult importWords(@RequestParam MultipartFile file)`
    批量导入单词（Excel）。
  - `public cn.wisestar.server.domain.dto.english.ImportResult fillDictionary(@RequestBody Map<String, Object> request)`
    从免费词典接口批量补全音标、释义、例句（只填充空字段）。权限 hasAuthority('english:word:update')。

### `api/src/main/java/cn/wisestar/server/api/EnglishWordStudentApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class EnglishWordStudentApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  英语单词学习接口（学生端）。
- 方法:
  - `public List<EnglishWordView> studyWords(@RequestParam(defaultValue = "10") Integer limit)`
    学生端：获取待学习/复习单词列表。
  - `public List<EnglishWordView> drillWords(@RequestParam(defaultValue = "10") Integer limit)`
    学生端：进入学习前强制巩固的单词（最近答错 + 复习到期，排除已熟悉）。
  - `public boolean drillCompletedToday()`
    学生端：当天是否已完成强制巩固（按账号 + 自然日，跨设备生效）。
  - `public void recordLearning(@RequestBody java.util.Map<String, Object> request)`
    学生端：记录学习结果（熟练度 + 下次复习时间）。
  - `public PaginationResponse<EnglishWordView> getWordBook(EnglishWordQuery query)`
    学生端：按条件筛选单词本。

### `api/src/main/java/cn/wisestar/server/api/ExerciseApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class ExerciseApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  练习接口（ExerciseApi）。
  **所属模块**：api 模块（Web 接口层，Spring MVC REST Controller）。

  **类职责**：提供"练习"（exercise）场景的查询接口——目前仅包含历史练习列表查询。 练习即用户对问卷/题库进行答题练习，历史练习记录从答卷数据（answer）中派生。

  **请求路径前缀**：类级路径为 `${api.prefix`/exercise}（api.prefix 通常为 /api）， 当前方法路径为 ${api.prefix}/exercise/list。

  **被谁调用**：前端"练习中心/历史练习"页面（需要登录且具备 exercise:list 权限）。

  **依赖的服务**：注入 AnswerService（shared 模块接口，rdbms 模块实现）—— 注意本类将练习查询复用答卷服务的能力（历史练习本质上是答卷记录的筛选视图）。

  **数据流**：前端 GET /api/exercise/list?pageNo=&pageSize= → 本类 historyExercise(HistoryExerciseQuery) → AnswerService#historyExercise → rdbms 实现 → 答卷 Mapper 按当前用户 + 练习类型筛选 → PaginationResponse → JSON。
- 方法:
  - `public PaginationResponse<ExerciseView> historyExercise(@Valid HistoryExerciseQuery query)`
    历史练习列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/exercise/list（如 /api/exercise/list）。

    **功能**：分页查询当前登录用户的"历史练习"记录（练习过的问卷/题库、 练习时间、成绩等），供练习中心历史列表页展示。

    **请求参数**：HistoryExerciseQuery（GET 查询参数，@Valid 校验）—— 分页参数（pageNo/pageSize）及练习筛选条件（如练习类型、状态、时间范围）。

    **返回值结构**：PaginationResponse（分页包装： total + 当前页练习记录列表）。

    **权限**：@PreAuthorize("hasAuthority('exercise:list')")——需要该权限点。

    **调用的下层 Service**：AnswerService#historyExercise(HistoryExerciseQuery)。

### `api/src/main/java/cn/wisestar/server/api/FileApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class FileApi`
- 注解: @RestController, @RequestMapping, @AllArgsConstructor
- **类说明**：
  文件管理接口（FileApi）。
  **所属模块**：api 模块（Web 接口层，Spring MVC REST Controller）。

  **类职责**：提供系统内文件（图片、附件、Excel 导入模板等）的上传、下载、 列表查询与删除能力，供管理后台"文件管理"页面使用；`FileService` 亦被答卷导出等模块复用。

  **请求路径前缀**：类级路径为 `${api.prefix`/file}（api.prefix 通常为 /api）， 各方法在类级路径上追加子路径。

  **被谁调用**：前端管理后台文件管理页。

  **依赖的服务**：注入 FileService（shared 模块接口，rdbms 模块实现）， 其内部负责文件落盘（本地/OSS 等存储策略）与文件元数据表的读写。

  **完整数据流（以 getFile 为例）**：

  ```
   前端 HTTP GET /api/file?id=xxx（FileQuery 绑定查询参数） --> FileApi#getFile(FileQuery) （本类） --> FileService#loadFile(FileQuery) （shared 接口） --> FileServiceImpl#loadFile(...) （rdbms 实现） --> 文件 Mapper 查询元数据 + 从存储读取二进制流 --> ResponseEntity 以字节流响应给前端
  ```
- 方法:
  - `public ResponseEntity<Resource> getFile(FileQuery query)`
    获取文件（按文件 id / 条件下载单个文件内容）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/file（如 /api/file?id=xxx）。

    **功能**：根据 FileQuery 中的条件定位一个文件，将其内容以 ResponseEntity 字节流形式返回；支持按 dispositionType 控制是内联预览（inline）还是附件下载（attachment），可携带自定义响应头。

    **请求参数**：FileQuery（GET 查询参数绑定）——包含文件 id（attachmentId）、 文件名、目标路径、dispositionType 等筛选/控制字段，详情见 shared 模块 FileQuery DTO。

    **返回值结构**：HTTP 200 + 文件二进制流（Resource），响应头含 Content-Disposition、 缓存头等；文件不存在时由服务层返回 404 响应。

    **调用的下层 Service**：FileService#loadFile(FileQuery)。

    **数据流**：GET 请求 → 本方法 → fileService.loadFile(query) → 查询文件元数据 → 读取存储二进制 → ResponseEntity 返回。
  - `public List<FileView> listFiles(FileQuery query)`
    获取文件列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/file/list（如 /api/file/list）。

    **功能**：按 FileQuery 中的条件（如所属项目、关联业务 id、文件类型等） 分页/筛选查询文件元数据列表，供前端文件管理列表展示。

    **请求参数**：FileQuery（GET 查询参数绑定，筛选条件）。

    **返回值结构**：`List`，FileView 为文件元数据视图 （文件名、路径、大小、上传时间、上传人等，详见 shared 模块 DTO）。

    **调用的下层 Service**：FileService#listFiles(FileQuery)。
  - `public FileView upload(UploadFileRequest request)`
    添加文件（上传文件）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/file/create（如 /api/file/create）。

    **功能**：接收 multipart/form-data 上传的文件（UploadFileRequest 为 表单字段绑定，含文件流、所属业务 id、文件类型等），将文件落盘存储并写入文件元数据表。

    **请求参数**：UploadFileRequest（multipart 表单绑定，非 JSON body）—— 含 file（MultipartFile 文件流）、projectId（所属项目）、业务类型等字段。

    **返回值结构**：FileView（新文件的元数据视图，含文件 id 供后续引用）。

    **调用的下层 Service**：FileService#upload(UploadFileRequest)。
  - `public void deleteImage(@RequestBody UploadFileRequest request)`
    删除文件。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/file/delete（如 /api/file/delete）。

    **功能**：按文件 id 删除文件——移除存储中的二进制文件并删除（或标记删除） 文件元数据记录。请求体为 JSON。

    **请求参数**：UploadFileRequest（@RequestBody JSON）——其中 id 字段标识要删除的文件。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **调用的下层 Service**：先取 `request.getId()`，再调用 FileService#deleteFile(String)（注意：本方法在 Controller 层只透传 id）。
  - `public ResponseEntity<Resource> downloadTemplate(String name)`
    下载导入 Excel 模板。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/file/downloadTemplate（如 /api/file/downloadTemplate?name=xxx）。

    **功能**：下载系统预置的 Excel 导入模板（如用户导入、题目导入模板）， 供管理员下载后按模板填写数据再批量导入。

    **请求参数**：name（GET 查询参数，导入模板名称，用于定位 classpath 下的模板文件）。

    **返回值结构**：ResponseEntity（Excel 模板文件字节流，附件下载）。

    **调用的下层 Service**：FileService#downloadTemplate(String)。

### `api/src/main/java/cn/wisestar/server/api/GrowthArchiveApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class GrowthArchiveApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  学员本人成长档案接口（GrowthArchiveApi）。
  **所属模块**：api 模块（Web 接口层，Spring MVC REST Controller）。

  **类职责**：为学员提供"精准破弱模型（WPB）"下的成长档案能力——查看本人每日学习轨迹（按天聚合叙述）、以学前检测基线为参照的成长对比，以及可打印的成长报告；报告可手动触发重新生成。studentId 由服务层固定为当前登录学员本人（Controller 调用时传 null），接口不接收外部传入的学员标识，学员只能访问本人数据。

  **请求路径前缀**：类级路径为 `${api.prefix}/student/growth`（api.prefix 通常为 /api）。

  **被谁调用**：前端学员端「我的成长档案」页面（学习轨迹/成长对比/成长报告）。

  **依赖的服务**：注入 GrowthArchiveService（shared 模块接口，rdbms 模块实现）——负责轨迹事件聚合、基线对比与成长报告读取/生成。

  **权限**：四个方法均为 `@PreAuthorize("isAuthenticated()")`（登录即可，不设功能级权限点）。
- 方法:
  - `public List<GrowthDailyView> timeline(@RequestParam(required = false) String subjectId, @RequestParam(required = false) String from, @RequestParam(required = false) String to)`
    每日学习轨迹（按日期倒序，每天一句面向家长的叙述）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/growth/timeline?subjectId=&from=&to=。

    **功能**：返回当前登录学员的每日学习轨迹（把同一天的全部轨迹事件聚合为一句面向家长的叙述，日期倒序）；优先调用系统 AI 生成，AI 未启用/失败时降级规则模板（纯文字不含数字）；`subjectId`/`from`/`to` 为空时不作该维度过滤。

    **请求参数**：subjectId（可空）、from（可空，起始时间）、to（可空，结束时间）。

    **返回值结构**：`List<GrowthDailyView>`（每日学习轨迹视图：date/content/model）。

    **调用的下层 Service**：GrowthArchiveService#dailyTimeline(null, subjectId, from, to)（studentId 固定为当前登录学员）。

    **权限**：isAuthenticated()。
  - `public GrowthCompareView compare(@RequestParam(required = false) String subjectId, @RequestParam(required = false) String semester)`
    成长对比（基线 vs 当前）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/growth/compare?subjectId=&semester=。

    **功能**：以学前检测基线为参照，返回本人当前各知识点/薄弱点的成长对比；`subjectId`/`semester` 为空时不作过滤。

    **请求参数**：subjectId（可空）、semester（可空）。

    **返回值结构**：`GrowthCompareView`（成长对比视图）。

    **调用的下层 Service**：GrowthArchiveService#compare(null, subjectId, semester)（studentId 固定为当前登录学员）。

    **权限**：isAuthenticated()。
  - `public GrowthReportView report(@RequestParam(required = false) String subjectId, @RequestParam(required = false) String semester)`
    读取本人成长报告。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/growth/report?subjectId=&semester=。

    **功能**：读取当前登录学员已生成的成长报告；尚未生成时由服务层决定返回空或规则模板。

    **请求参数**：subjectId（可空）、semester（可空）。

    **返回值结构**：`GrowthReportView`（成长报告视图）。

    **调用的下层 Service**：GrowthArchiveService#report(null, subjectId, semester)（studentId 固定为当前登录学员）。

    **权限**：isAuthenticated()。
  - `public GrowthReportView generate(@RequestBody GrowthReportRequest request)`
    生成/重新生成本人成长报告。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/student/growth/report/generate。

    **功能**：按请求参数为当前登录学员生成或覆盖重新生成成长报告，返回生成结果。

    **请求参数**：GrowthReportRequest（@RequestBody JSON：subjectId/semester 等）。

    **返回值结构**：`GrowthReportView`（成长报告视图）。

    **调用的下层 Service**：GrowthArchiveService#generate(GrowthReportRequest)。

    **权限**：isAuthenticated()。

### `api/src/main/java/cn/wisestar/server/api/HandRaiseApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class HandRaiseApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  学员举手反馈接口（类级路径 `${api.prefix}/hand-raise`）。学员题目页「举手」提交；教师端举手提醒列表、待处理数量与处理操作。
- 方法:
  - `public void create(@RequestBody HandRaiseRequest request)`
    学员提交举手反馈（登录即可，服务层校验当前账号为学员）。
  - `public PaginationResponse<HandRaiseView> list(HandRaiseQuery query)`
    举手反馈分页列表（`handraise:list`，按校区数据权限过滤）。
  - `public void handle(@RequestBody HandRaiseHandleRequest request)`
    处理举手反馈（`handraise:handle`）。
  - `public Map<String, Long> pendingCount()`
    待处理数量（`handraise:list`；explain / error / total）。

### `api/src/main/java/cn/wisestar/server/api/KnowledgeGraphApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class KnowledgeGraphApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  知识点关系图谱接口（类级路径 `${api.prefix}/knowledge-graph`）。管理端读取分层 DAG、保存/删除前置边并自检；学员端按小节取前置知识点与本人掌握度，只提示不拦截。
- 注入/字段:
  - `KnowledgeGraphService knowledgeGraphService`
- 方法:
  - `public KnowledgeGraphView graph(KnowledgeGraphQuery query)`
    读取某学科（可选年级/学期）的节点与关系边（`knowledge:graph:view` 或 `knowledge:list`）。
  - `public String saveEdge(@RequestBody KnowledgeEdgeRequest request)`
    保存关系边（同 from/to/relation 幂等更新，成环直接拒绝，`knowledge:graph:edit`）。
  - `public void deleteEdge(@RequestBody KnowledgeEdgeRequest request)`
    逻辑删除关系边（`knowledge:graph:edit`）。
  - `public KnowledgeGraphCheckView validate(KnowledgeGraphQuery query)`
    图谱自检：自环、端点缺失、跨学科与前置环路。
  - `public List<SectionPrerequisiteView> sectionPrerequisites(@RequestParam String sectionId)`
    学员端小节前置知识点（含本人掌握度，仅登录）。

### `api/src/main/java/cn/wisestar/server/api/KnowledgePointApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class KnowledgePointApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  知识点管理接口（知识管理板块最小学习单元）。
  **定位**：管理端「知识管理 → 知识点」页面数据源——知识点 CRUD + 题目绑定；知识点挂载于小节下（sectionId），列表支持学科/章节/小节三级下拉筛选； 知识点可配图片（imageUrl 为 /api/file/create 上传返回的 previewUrl）； 知识点关联的题目来自题目库（t_template），仅可绑定选择，不能在此新增。
- 方法:
  - `public PaginationResponse<KnowledgePointView> listKnowledgePoints(KnowledgePointQuery query)`
    知识点分页列表（三级下拉筛选）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/knowledge-point/list （如 /api/knowledge-point/list）。

    **请求参数**：KnowledgePointQuery（Query 参数： subjectId/chapterId/sectionId 均可选 + current/pageSize；都不传 → 全量分页）。

    **功能**：返回知识点分页（sort 升序），每项含三级归属名称 （subjectName/chapterName/sectionName）、内容设置 JSON 与已绑定题目数 questionCount。

    **返回值结构**：PaginationResponse（total + list， 元素为 KnowledgePointView）。
  - `public String addKnowledgePoint(@RequestBody KnowledgePointRequest request)`
    新增知识点。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/knowledge-point/create （如 /api/knowledge-point/create）。

    **请求参数**：KnowledgePointRequest（@RequestBody JSON： sectionId/name/sort/content/imageUrl）。

    **返回值结构**：新知识点 id（String）。
  - `public ImportResultView importKnowledgePoints(KnowledgePointImportRequest request)`
    批量导入知识点（multipart 表单：sectionId + file）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/knowledgePoint/import。

    **功能**：解析 Excel（列：知识点名/排序(选填)，首行为表头跳过）， 按 sectionId+name 去重后批量写入 t_knowledge_point。

    **权限**：hasAuthority('knowledge:create')。
  - `public void updateKnowledgePoint(@RequestBody KnowledgePointRequest request)`
    更新知识点（含内容设置 JSON 与图片地址）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/knowledge-point/update （如 /api/knowledge-point/update）。
  - `public void deleteKnowledgePoint(@RequestBody KnowledgePointRequest request)`
    删除知识点（连带逻辑删除其题目绑定）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/knowledge-point/delete （如 /api/knowledge-point/delete）。
  - `public void saveQuestions(@RequestBody KnowledgePointQuestionRequest request)`
    保存知识点-题目绑定（全量替换）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/knowledge-point/questions （如 /api/knowledge-point/questions）。

    **功能**：将题目库（t_template）中选中的题目整体绑定到知识点—— 先清空旧绑定再写入新绑定（事务内完成）。题目不能在此新增。

    **请求参数**：KnowledgePointQuestionRequest（@RequestBody JSON： knowledgePointId + questionIds[]）。
  - `public List<TemplateView> listQuestions(@RequestParam("knowledgePointId") String knowledgePointId)`
    查询知识点已绑定的题目列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/knowledge-point/questions （如 /api/knowledge-point/questions?knowledgePointId=xxx）。

    **功能**：返回该知识点已绑定的题目库题目（保持绑定顺序）， 供前端编辑绑定弹窗回显已选题目。

    **返回值结构**：TemplateView 列表。
  - `public List<TemplateView> listMatchedQuestions(@RequestParam("knowledgePointId") String knowledgePointId)`
    查询题库中「知识点标签」匹配该知识点的题目（无论是否已绑定）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/knowledge-point/questions/matched （如 /api/knowledge-point/questions/matched?knowledgePointId=xxx）。

    **功能**：题目在入库时带 subject/chapter/section/knowledgePoint 标签 （或旧数据 template JSON 内 attribute.knowledgePoint 快照），本接口按知识点名称 精确匹配这些标签，供教研平台「点击知识点自动列出关联题目并一键绑定」使用。

    **返回值结构**：TemplateView 列表（含未绑定的匹配题目，前端据此去重）。

### `api/src/main/java/cn/wisestar/server/api/MallGoodsApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class MallGoodsApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  积分商城商品接口。
  **定位**：商品列表学员端/后台共用（学员端仅看上架）；商品增删改由后台老师维护。
- 方法:
  - `public List<MallGoodsView> listGoods(@RequestParam(required = false) Integer status)`
    商品列表（学员端传 status=1 仅上架；后台不传返回全部）。
  - `public void createGoods(@RequestBody MallGoodsRequest request)`
    新增商品。
  - `public void updateGoods(@RequestBody MallGoodsRequest request)`
    编辑商品。
  - `public void deleteGoods(@RequestBody MallGoodsRequest request)`
    删除商品（逻辑删除）。

### `api/src/main/java/cn/wisestar/server/api/MallOrderApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class MallOrderApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  学币兑换订单接口。
  **定位**：学员端商城兑换与兑换记录（isAuthenticated）； 老师端核销申请列表与核销操作（mall:list / mall:update）。
- 方法:
  - `public MallOrderView create(@RequestBody MallOrderRequest request)`
    学员发起兑换（创建订单，暂时扣除学币并生成核销码）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/mall/order/create。

    **权限**：isAuthenticated()（服务层校验学员身份）。
  - `public List<MallOrderView> mine()`
    学员兑换记录（我的订单）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/mall/order/mine。

    **权限**：isAuthenticated()（服务层校验学员身份）。
  - `public List<MallOrderView> list(MallOrderRequest request)`
    老师端核销申请列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/mall/order/list?status=&keyword=。

    **权限**：hasAuthority('mall:list')。
  - `public MallOrderView verify(@RequestBody MallOrderRequest request)`
    老师端核销（凭核销码完成订单，学币正式扣除）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/mall/order/verify。

    **权限**：hasAuthority('mall:update')。

### `api/src/main/java/cn/wisestar/server/api/MathPaperApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class MathPaperApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  数学组卷接口（后台管理端）。类级路径 `${api.prefix}/math/paper`，三个接口均要求 `template:list`：`/meta` 下发组卷可选树与题量统计，`/students` 按学号/姓名搜学员，`/generate` 生成含答案与解析的试卷。
- 方法:
  - `public MathPaperMetaView meta()`
    组卷配置元数据（年级→册别→章节→小节→知识点树 + 难度/题型题量）。
  - `public List<MathPaperStudentView> students(@RequestParam(required = false) String keyword)`
    按学号/姓名搜索学员（空关键字返回前 20 名）。
  - `public MathPaperView generate(@RequestBody MathPaperRequest request)`
    通用组卷或按学员错题组卷，返回可直接打印的试卷与答案解析。

### `api/src/main/java/cn/wisestar/server/api/OrderApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class OrderApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  学员订单接口（学员管理模块）。
  **定位**：管理端「学员管理 → 订单管理」页面数据源——为学员创建订单 开通 AI 自习室权限（学科多选 × 年级多选 × 册别多选 × 教材版本 × 账号时长）。
- 方法:
  - `public OrderView createOrder(@RequestBody OrderRequest request)`
    创建订单。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/order/create（如 /api/order/create）。

    **功能**：校验学员/学科/年级/册别/时长 → 服务端计算有效期 → 同一事务内写入订单主表与权限表（学科×年级×册别笛卡尔积展开）。

    **请求参数**：OrderRequest（@RequestBody JSON： studentId/subjectIds[]/grades[]/terms[]/version/duration/durationUnit；terms 可选，空表示不限册别）。

    **返回值结构**：OrderView（含学员信息、学科名称、册别、有效期）。
  - `public PaginationResponse<OrderView> listOrders(OrderQuery query)`
    订单分页列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/order/list（如 /api/order/list）。

    **请求参数**：OrderQuery（GET 参数：current/pageSize/studentId/studentName/status）。

    **返回值结构**：PaginationResponse（total + list）。
  - `public void cancelOrder(@RequestBody OrderRequest request)`
    作废订单。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/order/cancel（如 /api/order/cancel）。

    **功能**：订单状态置 0 作废，并逻辑删除该订单的全部权限行。
  - `public void deleteOrder(@RequestBody OrderRequest request)`
    删除订单。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/order/delete（如 /api/order/delete）。

    **功能**：逻辑删除订单与该订单的全部权限行。

### `api/src/main/java/cn/wisestar/server/api/OpenResearchApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class OpenResearchApi`
- 注解: @Slf4j, @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  教研平台只读开放接口。全部路由挂在 `/open/research/v1/**`，不经过 JWT，改用 `X-Research-Token` 服务令牌校验；只读、不新增表、不写业务数据。令牌取 `research.open.token`，缺省回退 `RESEARCH_OPEN_TOKEN` 或 `dev-research-token`。该前缀只在回环/私网暴露，nginx 不转发 `/open/`。
- 注入/字段:
  - `UserService userService`
  - `PasswordEncoder passwordEncoder`
  - `KnowledgeGraphService knowledgeGraphService`
  - `SubjectService subjectService`
  - `ChapterService chapterService`
  - `SectionService sectionService`
  - `KnowledgePointService knowledgePointService`
  - `TemplateService templateService`
  - `String openToken`
- 方法:
  - `public VerifyResult verify(String token, VerifyRequest request)`
    账号校验：POST `/open/research/v1/auth/verify`；校验密码、拒绝学员与停用账号，返回 `{userId, username, name, userType, roleCodes}`。角色映射 `admin→ADMIN`、`principal→SUPERVISOR`、`teacher/consultant→TEACHER`。
  - `public Map<String, Object> ping(String token)`
    健康探针：GET `/ping`，返回 `{ok:true, version:"v1"}`。
  - `public List<SubjectView> knowledgeSubjects(String token)`
    学科列表：GET `/knowledge/subjects`。
  - `public KnowledgeGraphView knowledgeGraph(String token, KnowledgeGraphQuery query)`
    知识点关系图谱：GET `/knowledge/graph`，按学科与可选年级/学期只读返回节点与边。
  - `public List<RemoteChapter> knowledgeChapters(String token, String subjectId, String grade, String term)`
    章节列表：GET `/knowledge/chapters`，供教研平台远端选题教材树。
  - `public List<RemoteSection> knowledgeSections(String token, String chapterId, String grade, String term)`
    小节列表：GET `/knowledge/sections`。
  - `public List<RemoteKnowledgePoint> knowledgePoints(String token, String sectionId, String chapterId, String subjectId, String grade, String term)`
    知识点列表：GET `/knowledge/knowledge-points`，内部按 `current=1/pageSize=1000` 取全量后映射。
  - `public RemotePage<RemoteQuestion> questions(String token, Integer current, Integer pageSize, String type, String difficulty, String subject, String grade, String knowledgePoint, String keyword)`
    题库分页：GET `/questions`，`pageSize` 上限 50；复用 `TemplateQuery.unscoped=true` 跳过创建人/共享过滤；题型/难度兼容中文与枚举名。
  - `public RemoteQuestion question(String token, String id)`
    题目详情：GET `/questions/{id}`，内部走 `TemplateService.getTemplate`，不存在返回 `ProjectNotFound`。

### `api/src/main/java/cn/wisestar/server/api/PracticeApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class PracticeApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  练习接口（学员端练习交卷落库）。
  **定位**：AI 自习室学员端练习闭环的数据落点——交卷后调用本接口， 后端复核判分并写入 t_practice_record / t_practice_detail（错题标记）。
- 方法:
  - `public PracticeResultView submitPractice(@RequestBody PracticeSubmitRequest request)`
    提交一次练习（交卷落库 + 错题标记）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/practice/submit （如 /api/practice/submit）。

    **功能**：接收前端逐题作答结果，后端按题目 id 回源并复核判分， 写入练习会话记录与逐题明细；is_correct=0 的明细即错题，供错题本查询。

    **请求参数**：PracticeSubmitRequest（@RequestBody JSON： mode/repoId/durationMs/items[{questionId, answer}]）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("isAuthenticated()")（学员端登录即可提交）。

    **调用的下层 Service**：PracticeService#submitPractice(PracticeSubmitRequest)。
  - `public PaginationResponse<WrongQuestionView> listWrongQuestions(WrongQuestionQuery query)`
    分页查询错题库（题目 × 学员聚合）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/practice/wrong-list （如 /api/practice/wrong-list）。

    **功能**：管理端「错题库管理」页面数据源——从 t_practice_detail（is_correct=0） 按题目 + 学员聚合错题，返回题目信息、学员、累计错误次数、最近做错时间与最近答案。

    **请求参数**：WrongQuestionQuery（Query 参数： repoId/questionType/keyword/startTime/endTime/current/pageSize）。

    **返回值结构**：PaginationResponse（total + list， 元素为 WrongQuestionView）。

    **权限**：@PreAuthorize("isAuthenticated()")（登录用户可查看错题库）。

    **调用的下层 Service**：PracticeService#listWrongQuestions(WrongQuestionQuery)。
  - `public void saveWrongReason(@RequestBody WrongReasonRequest request)`
    保存错题错误归因（学员标注）。

### `api/src/main/java/cn/wisestar/server/api/RepoApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class RepoApi`
- 注解: @RequestMapping, @RequiredArgsConstructor, @RestController
- **类说明**：
  题库接口（RepoApi）。
  **所属模块**：api 模块（Web 接口层，Spring MVC REST Controller）。

  **类职责**：提供"题库"（Repo）管理接口：题库列表/详情、题库增删改、 批量创建（从模板批量入题）、模板绑定/解绑、从题库挑题、模板导入题库、 以及"我的笔记"（UserBook）的列表/增改删，和题库题目导出。

  **请求路径前缀**：类级路径为 `${api.prefix`/repo}（api.prefix 通常为 /api）， 各方法再追加子路径（如 /api/repo/list、/api/repo/book/list 等）。

  **被谁调用**：前端管理后台：题库管理页（题目库维护）、问卷编辑器 （从题库挑题）、笔记管理页（我的笔记）。

  **依赖的服务**：注入 RepoService（shared 模块接口，rdbms 模块实现）—— 负责题库 CRUD、模板绑定、挑题、笔记、导出等业务。

  **数据流概览**：前端 HTTP 请求 → 本类方法（权限注解）→ RepoService → rdbms 实现 → 题库/模板关联/笔记 Mapper → 数据库 → 视图 DTO 返回。
- 方法:
  - `public PaginationResponse<RepoView> listRepo(RepoQuery query)`
    获取题库列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/repo/list（如 /api/repo/list）。

    **功能**：分页查询题库列表（按名称/标签/类型筛选），供题库管理页展示。

    **请求参数**：RepoQuery（GET 查询参数）——分页 + 筛选条件。

    **返回值结构**：PaginationResponse（分页包装的题库列表）。

    **权限**：@PreAuthorize("hasAuthority('repo:list')")。

    **调用的下层 Service**：RepoService#listRepo(RepoQuery)。
  - `public RepoView getRpo(String id)`
    获取题库详情。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/repo（如 /api/repo?id=xxx）。 由类级路径 + 方法级 @GetMapping（无路径值）组合映射。

    **功能**：按 id 获取题库详情（含题库下题目列表）。

    **请求参数**：id（GET 查询参数，题库 id）。

    **返回值结构**：RepoView（题库详情视图）。

    **权限**：@PreAuthorize("hasAuthority('repo:detail')")。

    **调用的下层 Service**：RepoService#getRpo(String)。
  - `public void addRepo(@RequestBody RepoRequest request)`
    创建题库。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/repo/create（如 /api/repo/create）。

    **功能**：新建题库（题库名称、类型、题目列表等）。

    **请求参数**：RepoRequest（@RequestBody JSON，题库信息）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('repo:create')")。

    **调用的下层 Service**：RepoService#addRepo(RepoRequest)。
  - `public void updateRepo(@RequestBody RepoRequest request)`
    更新题库。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/repo/update（如 /api/repo/update）。

    **功能**：更新题库信息（含题目列表的增删改）。

    **请求参数**：RepoRequest（@RequestBody JSON，含题库 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('repo:update')")。

    **调用的下层 Service**：RepoService#updateRepo(RepoRequest)。
  - `public void deleteRepo(@RequestBody RepoRequest request)`
    删除题库。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/repo/delete（如 /api/repo/delete）。

    **功能**：按 id 删除题库（逻辑删除，由服务层实现）。

    **请求参数**：RepoRequest（@RequestBody JSON，含题库 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('repo:delete')")。

    **调用的下层 Service**：RepoService#deleteRepo(RepoRequest)。
  - `public void batchAddRepoTemplate(@RequestBody RepoTemplateRequest request)`
    批量创建题库（从模板批量入题）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/repo/batchCreate （如 /api/repo/batchCreate）。

    **功能**：将一批问卷/问题模板（Template）批量导入/绑定到题库，快速初始化题库。

    **请求参数**：RepoTemplateRequest（@RequestBody JSON）——题库与模板关联信息。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('repo:create')")。

    **调用的下层 Service**：RepoService#batchAddRepoTemplate(RepoTemplateRequest)。
  - `public void bindTemplates(@RequestBody RepoTemplateRequest request)`
    批量绑定已有题目到题库。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/repo/bind（如 /api/repo/bind）。

    **功能**：将题目管理中的一批已有题目（ids）绑定到指定题库（repoId）， 仅更新题目归属，不修改题目内容；已在目标题库的题目自动跳过（幂等）。

    **请求参数**：RepoTemplateRequest（@RequestBody JSON，repoId + ids）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('repo:create')")。

    **调用的下层 Service**：RepoService#bindTemplates(RepoTemplateRequest)。
  - `public void batchUnBindTemplate(@RequestBody RepoTemplateRequest request)`
    模板解绑题库。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/repo/unbind（如 /api/repo/unbind）。

    **功能**：将题库与一批模板解除绑定（题目从题库中移除关联，不删除模板本身）； 同时清空练习内分值（attribute.examScore / examBlankScores），避免重新加入其他练习时带出旧分值。

    **请求参数**：RepoTemplateRequest（@RequestBody JSON，题库与模板关联信息）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('repo:update')")。

    **调用的下层 Service**：RepoService#batchUnBindTemplate(RepoTemplateRequest)。
  - `public List<SurveySchema> pickQuestionFromRepo(@RequestBody List<ProjectSetting.RandomSurveyCondition> repos)`
    从题库里面挑选试题。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/repo/pick（如 /api/repo/pick）。

    **功能**：问卷编辑器"随机抽题"场景——按随机条件（题库 + 抽题数量）从题库 挑选题目，返回可直接放入问卷 schema 的题目数据。

    **请求参数**：`List`（@RequestBody JSON 数组）—— 每个元素描述一次随机抽题条件（题库 id、抽题数等）。

    **返回值结构**：`List`（挑选出的题目 schema 列表）。

    **调用的下层 Service**：RepoService#pickQuestionFromRepo(List)。
  - `public void importFromTemplate(RepoTemplateRequest request)`
    从模板导入题库。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/repo/import（如 /api/repo/import）。

    **功能**：将指定模板导入到题库中（与 batchCreate 类似，导入方向为模板 → 题库）。

    **请求参数**：RepoTemplateRequest（@RequestBody JSON，题库与模板关联信息）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('repo:create')")。

    **调用的下层 Service**：RepoService#importFromTemplate(RepoTemplateRequest)。
  - `public PaginationResponse<UserBookView> listUserBook(UserBookQuery query)`
    我的笔记列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/repo/book/list（如 /api/repo/book/list）。

    **功能**：分页查询当前用户的"笔记"列表（对题目/知识点的个人笔记）， 供笔记管理页展示。

    **请求参数**：UserBookQuery（GET 查询参数）——分页 + 筛选条件。

    **返回值结构**：PaginationResponse。

    **权限**：@PreAuthorize("hasAuthority('repo:book')")。

    **调用的下层 Service**：RepoService#listUserBook(UserBookQuery)。
  - `public void createUserBook(@RequestBody UserBookRequest request)`
    创建笔记。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/repo/book/create （如 /api/repo/book/create）。

    **功能**：为当前用户创建一条笔记。

    **请求参数**：UserBookRequest（@RequestBody JSON）——笔记内容及关联题目/知识点。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('repo:book')")。

    **调用的下层 Service**：RepoService#createUserBook(UserBookRequest)。
  - `public UserBookView updateUserBook(@RequestBody UserBookRequest request)`
    更新笔记。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/repo/book/update （如 /api/repo/book/update）。

    **功能**：更新笔记内容，返回更新后的笔记视图。

    **请求参数**：UserBookRequest（@RequestBody JSON，含笔记 id）。

    **返回值结构**：UserBookView（更新后的笔记视图）。

    **权限**：@PreAuthorize("hasAuthority('repo:book')")。

    **调用的下层 Service**：RepoService#updateUserBook(UserBookRequest)。
  - `public void deleteUserBook(@RequestBody UserBookRequest request)`
    删除笔记。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/repo/book/delete （如 /api/repo/book/delete）。

    **功能**：按 id 删除当前用户的笔记。

    **请求参数**：UserBookRequest（@RequestBody JSON，含笔记 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('repo:book')")。

    **调用的下层 Service**：RepoService#deleteUserBook(UserBookRequest)。
  - `public void exportRepoQuestions(RepoRequest request)`
    导出题库题目。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/repo/export（如 /api/repo/export）。

    **功能**：将题库中的题目导出为 Excel 文件（响应流由服务层写出）。 注意：权限注解被注释掉（见代码中的 @PreAuthorize 注释行），当前任何登录用户均可导出。

    **请求参数**：RepoRequest（GET 查询参数，含题库 id/筛选条件）。

    **返回值结构**：无方法返回值；服务层直接把 Excel 写入 HTTP 响应流。

    **调用的下层 Service**：RepoService#exportRepoQuestions(RepoRequest)。
  - `public void downloadImportTemplate()`
    下载题目导入模板（标准单表 29 列，含「填写说明」sheet）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/repo/import/template （如 /api/repo/import/template）。

    **功能**：下载仅供导入使用的空模板（不包含任何题目数据，避免把存量题目 当作模板行再次导入）。模板列：学科/题型/章节/知识点/题目/选项A~H/难易程度/ 正确答案1~12/解析/标签。

    **返回值结构**：无方法返回值；服务层直接把 Excel 写入 HTTP 响应流。

    **权限**：@PreAuthorize("hasAuthority('repo:create')")。

    **调用的下层 Service**：RepoService#downloadImportTemplate()。
  - `public List<RepoView> myRepos()`
    学员端「我的题库」。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/repo/my（如 /api/repo/my）。

    **功能**：查询当前登录学员可练习的题库列表 （老师手动分配 ∪ 系统按标签自动匹配），每项回填题目总数。 学员端选题页以此为数据源，只能选择分配到的题库，不能勾选单题。

    **返回值结构**：List。

    **权限**：@PreAuthorize("isAuthenticated()")——登录即可（学员端入口）。

    **调用的下层 Service**：RepoService#myRepos()。
  - `public void assignRepo(@RequestBody RepoAssignRequest request)`
    老师手动分配题库给学员。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/repo/assign（如 /api/repo/assign）。

    **功能**：为指定学员批量分配题库（幂等，已分配的跳过）。 分配后学员端「我的题库」即可见。

    **请求参数**：RepoAssignRequest（@RequestBody JSON）——userId + repoIds。

    **权限**：@PreAuthorize("hasAuthority('repo:list')")。

    **调用的下层 Service**：RepoService#assignRepo(String, java.util.List)。
  - `public void deleteAssign(@RequestBody RepoAssignRequest request)`
    删除分配记录。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/repo/assign/delete（如 /api/repo/assign/delete）。

    **功能**：按分配记录 id 批量删除（逻辑删除），删除后学员端不再可见该题库。

    **请求参数**：RepoAssignRequest（@RequestBody JSON）——ids。

    **权限**：@PreAuthorize("hasAuthority('repo:list')")。

    **调用的下层 Service**：RepoService#deleteAssign(java.util.List)。
  - `public List<RepoAssignView> listAssign(String userId)`
    查询学员分配记录（管理端）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/repo/assign/list（如 /api/repo/assign/list）。

    **功能**：查询指定学员（或全部）的题库分配记录，含学员姓名/题库名称。

    **请求参数**：userId（GET 查询参数，可选，为空查全部）。

    **返回值结构**：List。

    **权限**：@PreAuthorize("hasAuthority('repo:list')")。

    **调用的下层 Service**：RepoService#listAssign(String)。
  - `public Set<String> getUserTags(String userId)`
    查询学员标签。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/repo/user/tags（如 /api/repo/user/tags）。

    **功能**：查询学员标签（category=user），用于「按标签自动分配题库」的规则设置。

    **请求参数**：userId（GET 查询参数，必填）。

    **返回值结构**：Set。

    **权限**：@PreAuthorize("hasAuthority('repo:list')")。

    **调用的下层 Service**：RepoService#getUserTags(String)。
  - `public void saveUserTags(@RequestBody RepoAssignRequest request)`
    保存学员标签。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/repo/user/tags（如 /api/repo/user/tags）。

    **功能**：覆盖式保存学员标签（category=user）。题库 tag 与学员标签有交集时， 系统自动将该题库分配到该学员的「我的题库」。

    **请求参数**：RepoAssignRequest（@RequestBody JSON）——userId + tags。

    **权限**：@PreAuthorize("hasAuthority('repo:list')")。

    **调用的下层 Service**：RepoService#saveUserTags(String, String[])。
  - `public RepoBindLocationView listRepoLocations(@RequestParam("repoId") String repoId)`
    练习绑定位置反查。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/repo/locations?repoId=（如 /api/repo/locations）。

    **功能**：按 t_chapter_repo / t_section_repo 反查该练习绑定的章节/小节， 供练习详情页回显知识投放范围并跳转习题列表页定位。

    **权限**：@PreAuthorize("hasAuthority('repo:list')")。

    **调用的下层 Service**：RepoService#listRepoLocations(String)。
  - `public List<NodeQuestionView> listNodeQuestions(@RequestParam("nodeType") String nodeType, @RequestParam("nodeId") String nodeId, @RequestParam(value = "withAnswer", required = false) Boolean withAnswer)`
    节点刷题内容预览（习题列表页）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/repo/node/questions?nodeType=&nodeId=&withAnswer=。

    **功能**：按节点聚合该节点刷题将命中的题目（练习题目 + 知识点直绑题目， 与学员端 study/questions 同语义），供管理端核验绑定配置。

    **权限**：@PreAuthorize("hasAuthority('repo:list')")。

    **调用的下层 Service**：RepoService#listNodeQuestions(String, String, Boolean)。

### `api/src/main/java/cn/wisestar/server/api/SectionApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class SectionApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  小节管理接口（知识管理板块三级维度）。
  **定位**：管理端「知识管理 → 小节」页面数据源——小节 CRUD； 小节挂载于章节下（chapterId），列表按章节过滤，供顶部下拉三级联动使用； 小节的"内容设置/练习设置"为 JSON 文本透传存储。
- 方法:
  - `public List<SectionView> listSections(SectionRequest query)`
    小节列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/section/list（如 /api/section/list）。

    **请求参数**：SectionRequest（Query 参数：chapterId 可选， 不传返回全部小节）。

    **功能**：返回小节列表（sort 升序），每项含该小节下的知识点数 knowledgePointCount、已绑定题库数 repoCount 与内容/练习设置 JSON 原文。

    **返回值结构**：SectionView 列表。
  - `public String addSection(@RequestBody SectionRequest request)`
    新增小节。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/section/create（如 /api/section/create）。

    **请求参数**：SectionRequest（@RequestBody JSON： chapterId/name/sort/content/practice）。

    **返回值结构**：新小节 id（String）。
  - `public ImportResultView importSections(SectionImportRequest request)`
    批量导入小节（multipart 表单：chapterId + file）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/section/import。

    **功能**：解析 Excel（列：小节名/排序(选填)，首行为表头跳过）， 按 chapterId+name 去重后批量写入 t_section。

    **权限**：hasAuthority('knowledge:create')。
  - `public void updateSection(@RequestBody SectionRequest request)`
    更新小节（含内容设置/练习设置 JSON）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/section/update（如 /api/section/update）。
  - `public void deleteSection(@RequestBody SectionRequest request)`
    删除小节（级联逻辑删除其下知识点及题库绑定）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/section/delete（如 /api/section/delete）。
  - `public void saveRepos(@RequestBody SectionRepoRequest request)`
    保存小节-题库绑定（全量替换）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/section/repos （如 /api/section/repos）。

    **功能**：将题库管理（t_repo）中选中的题库整体绑定到小节—— 先清空旧绑定再写入新绑定（事务内完成）。题库只能来自题库管理，不能在此新增。

    **请求参数**：SectionRepoRequest（@RequestBody JSON： sectionId + repoIds[]）。
  - `public List<SectionRepoView> listRepos(@RequestParam("sectionId") String sectionId)`
    查询小节已绑定的题库列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/section/repos （如 /api/section/repos?sectionId=xxx）。

    **功能**：返回该小节已绑定的题库（保持绑定顺序）， 供前端编辑绑定弹窗回显已选题库。

    **返回值结构**：SectionRepoView 列表。

### `api/src/main/java/cn/wisestar/server/api/StudentApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class StudentApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  学员管理接口（学员管理模块）。
  **定位**：管理端「学员管理 → 学员列表」页面数据源——学员 CRUD； 新增学员自动生成「字母 + 6 位数字」学号（如 a000001）并创建学员登录账号（初始密码 123456）。
- 方法:
  - `public StudentView addStudent(@RequestBody StudentRequest request)`
    新增学员。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/student/create（如 /api/student/create）。

    **功能**：校验姓名/联系号码必填与组合查重 → 自动生成「字母 + 6 位数字」唯一学号 → 同一事务内写入学员主数据与登录账号（学号即账号，初始密码 123456）。

    **请求参数**：StudentRequest（@RequestBody JSON：name/age/phone/school/campus）。

    **返回值结构**：StudentView（含系统生成的学号）。
  - `public PaginationResponse<StudentView> listStudents(StudentQuery query)`
    学员分页列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/list（如 /api/student/list）。

    **请求参数**：StudentQuery（GET 参数：current/pageSize/name/studentNo/phone）。

    **返回值结构**：PaginationResponse（total + list）。
  - `public void updateStudent(@RequestBody StudentRequest request)`
    更新学员（学号不可修改）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/student/update（如 /api/student/update）。
  - `public void deleteStudent(@RequestBody StudentRequest request)`
    删除学员（逻辑删除）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/student/delete（如 /api/student/delete）。
  - `public StudentView myStudentInfo()`
    当前登录学员信息（学员端档案展示）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/me（如 /api/student/me）。

    **功能**：按当前登录用户ID查询 t_student 返回学员视图（学号/姓名/年龄/ 联系号码/学校/校区）；系统用户调用返回 400 校验异常。

    **返回值结构**：StudentView。
  - `public StudentPermissionView permissions()`
    学员有效权限（多条有效订单合并）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/permissions。

    **功能**：返回可访问的学科（含名称）、年级、教材版本（expire_at > NOW()）， 供学员端按订单授予范围过滤内容。

    **权限**：isAuthenticated()（学员端登录即可）。
  - `public StudentStatsView stats()`
    学员学习统计（首页真实化，基于练习记录聚合）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/stats。

    **权限**：isAuthenticated()（学员端登录即可）。
  - `public List<StudentSubjectView> studySubjects()`
    学员端学科列表（按订单有效权限过滤，含有效授权册别 terms）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/study/subjects。

    **权限**：isAuthenticated()（服务层校验学员身份与订单权限）。
  - `public List<ChapterView> studyChapters(@RequestParam(required = false) String subjectId, @RequestParam(required = false) String grade)`
    学员端章节列表（按订单权限过滤学科与年级）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/study/chapters?subjectId=&grade=。
  - `public List<SectionView> studySections(@RequestParam(required = false) String chapterId)`
    学员端小节列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/study/sections?chapterId=。
  - `public List<KnowledgePointView> studyPoints(@RequestParam(required = false) String sectionId)`
    学员端知识点列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/study/points?sectionId=。
  - `public StudentStudyProgressView studyProgress(@RequestParam(required = false) String subjectId, @RequestParam(required = false) String versionId)`
    学员端学科学习进度（章节 → 知识点掌握度/评级/薄弱）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/study/progress?subjectId=&versionId=。
  - `public List<StudentQuestionView> studyQuestions(@RequestParam(required = false) String sectionId, @RequestParam(required = false) String knowledgePointId, @RequestParam(required = false) List<String> knowledgePointIds, @RequestParam(required = false) String repoId, @RequestParam(required = false) String questionId, @RequestParam(required = false) Integer count, @RequestParam(required = false) Integer perKp, @RequestParam(required = false) Boolean groupByKp, @RequestParam(required = false) List<String> types, @RequestParam(required = false) String difficulty, @RequestParam(required = false) Boolean random, @RequestParam(required = false) Boolean exposeAnswer, @RequestParam(required = false) String usage)`
    学员端练习/试炼题目（剥离标准答案）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/study/questions?sectionId=&knowledgePointIds=&count=&types=&difficulty=&random=&perKp=。
  - `public SectionPracticeConfig practiceConfig(@RequestParam(required = false) String sectionId)`
    学员端小节练习配置（出题策略来源）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/practice/config?sectionId=。
  - `public void uploadActivity(@RequestBody StudentActivityRequest request)`
    学员端实时位置上报（路由变化/进入习题时调用）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/student/activity。

    **权限**：isAuthenticated()（服务层校验学员身份）。
  - `public List<StudentActivityView> activities()`
    后台学员实时位置列表（老师监控）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/activities。

    **权限**：hasAuthority('student:list')（后台老师/管理员）。
  - `public void addCoin(@RequestBody StudentCoinRequest request)`
    老师给学员发放学币（student:update）。
  - `public StudentPreviewCompleteView completePreview(@RequestBody StudentPreviewCompleteRequest request)`
    学员预习完成（知识点预习讲完后的「预习完成」按钮）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/student/preview/complete。

    **功能**：标记该小节/知识点预习完成（学习完成度 100%）并结算奖励 （学习币 +5 / 学海积分 +3）；同一目标仅首次结算，重复调用不重复发放。
    请求可选携带 `items`（预习例题检测作答），后端回源复核判分后刷新知识点掌握度。

    **权限**：isAuthenticated()（服务层校验学员身份）。
  - `public StudentProfileView profile()`
    个人中心档案（姓名/学号/头衔/累计积分/知识点/薄弱数）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/profile。
  - `public StudentPointsView points()`
    个人中心-积分板块（积分/头衔/下一目标/规则/最近明细）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/points。
  - `public StudentCoinsView coins()`
    本学期学习币（分学科 + 手动发币，单科上限 10000）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/coins。
  - `public StudentTodayView today()`
    学员端主页今日总览 + 积分获取引导。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/today。
  - `public List<StudentWeakView> weakList()`
    薄弱知识点列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/weak/list。
  - `public List<StudentWeakTimelineView> weakTimeline(@RequestParam(required = false) String subjectId)`
    薄弱点变化时间线（discovered / conquered / reopened 留痕）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/weak/timeline?subjectId=。

    **权限**：isAuthenticated()。
  - `public WeakCompareView weakCompare(@RequestParam(required = false) String subjectId)`
    薄弱点对比（首次检测基线 vs 当前）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/weak/compare?subjectId=。

    **权限**：isAuthenticated()。
  - `public StudentKnowledgeDetailView knowledgeDetail(@RequestParam String knowledgePointId)`
    知识点详情（掌握度/评级/薄弱/预习状态）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/student/knowledge/detail?knowledgePointId=。
  - `public StudentPreviewCompleteView completeLearning(@RequestBody StudentLearningCompleteRequest request)`
    学习完成统一结算（预习/练习/试炼/错题订正等）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/student/learning/complete。
  - `public StudentWrongRedoView wrongRedo(@RequestBody StudentWrongRedoRequest request)`
    错题重做（答对则订正、移出错题本、刷新薄弱并结算奖励）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/student/wrong/redo。
  - `public StudentWeakConquerView weakConquer(@RequestBody StudentWeakConquerRequest request)`
    薄弱知识点攻克（复测达标后消除薄弱并结算奖励）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/student/weak/conquer。
  - `public List<StudentQuestionView> weakPractice(@RequestParam(required = false) String subjectId, @RequestParam(required = false) Integer count)`
    跨单元薄弱点专攻组卷。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/student/practice/weak?subjectId=&count=。

    **功能**：按学科汇集薄弱知识点跨单元组卷，返回剥离标准答案的题目列表；`subjectId` 为空时不限定学科，`count` 为空时默认 20。

    **权限**：isAuthenticated()。

### `api/src/main/java/cn/wisestar/server/api/StudentCheckinApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class StudentCheckinApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  学员每日签到接口。
- 方法:
  - `public StudentCheckinView view()`
    查询当日签到状态。
  - `public StudentCheckinView checkin()`
    领取当日签到奖励。

### `api/src/main/java/cn/wisestar/server/api/StudentOnlineChestApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class StudentOnlineChestApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  学员端在线时长宝箱接口。
  宝箱状态随 `POST /student/study/heartbeat` 返回；本接口用于领取已达档宝箱， 按「学员 + 档位 + 日期」幂等，复用统一奖励账本。
- 方法:
  - `public StudentOnlineChestClaimView claim(@RequestBody StudentOnlineChestClaimRequest request)`
    领取在线时长宝箱。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/student/online/chest/claim（如 /api/student/online/chest/claim）。

    **请求参数**：StudentOnlineChestClaimRequest（tier 档位分钟数 30/60/120；subjectId 可空）。

    **返回值结构**：StudentOnlineChestClaimView（本次到账学习币 + 最新宝箱状态）。

### `api/src/main/java/cn/wisestar/server/api/StudentReviewApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class StudentReviewApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  记忆调度与薄弱攻克接口（类级路径 `${api.prefix}/student`，全部仅登录）。`userId` 由服务端从登录上下文取，接口不接收学员标识。
- 注入/字段:
  - `MemoryReviewService memoryReviewService`
- 方法:
  - `public ReviewPlanView plan(@RequestParam(required = false) String subjectId)`
    今日复习计划。
  - `public List<ReviewQueueItemView> queue(@RequestBody(required = false) ReviewQueueRequest request)`
    复习队列。
  - `public ReviewAnswerResult answer(@RequestBody ReviewAnswerCommand command)`
    作答入账并更新 FSRS/SM-2 调度。
  - `public ReviewForecastView forecast(@RequestParam(required = false) String subjectId, @RequestParam(defaultValue = "30") Integer days)`
    未来到期预测。
  - `public List<WeakBoardItemView> weakBoard(@RequestParam(required = false) String subjectId, @RequestParam(defaultValue = "50") Integer limit)`
    薄弱看板。
  - `public List<ReviewQueueItemView> weakSession(@RequestBody(required = false) WeakSessionRequest request)`
    攻克训练组卷。
  - `public int backfill()`
    幂等回填既有学习记录到调度表，返回新增条数。

### `api/src/main/java/cn/wisestar/server/api/StudentStudyApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class StudentStudyApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  学员学习会话与总结接口。
  学员端周期性上报心跳以累计学习时长；会话累计满 60 分钟自动生成当日学习总结。 学员可查看本人总结，教师/管理员可查看指定学员总结。
- 方法:
  - `public StudyHeartbeatView heartbeat(@RequestBody(required = false) StudyHeartbeatRequest request)`
    学员学习心跳（每 5 分钟及页面可见性变化时上报）。
  - `public StudySummaryView getMySummary()`
    学员查看本人当日学习总结。
  - `public StudySummaryView getStudentSummary(@RequestParam String studentId, @RequestParam(required = false) String date)`
    教师/管理员查看指定学员某日学习总结。

### `api/src/main/java/cn/wisestar/server/api/StudentSupervisionApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class StudentSupervisionApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  学员督学接口（教师端查看学员学习状态）
- 方法:
  - `public List<StudentSupervisionView> getOnlineStudents()`
    获取在线学员列表（只显示在线学员）

### `api/src/main/java/cn/wisestar/server/api/StudentTaskApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class StudentTaskApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  学员任务接口（管理端任务发布 + 学员端任务展示）
- 方法:
  - `public boolean assignTasks(@RequestBody StudentTaskDTO request)`
    给学生分配任务（同一学生最多 3 个任务）
  - `public List<StudentTaskView> getStudentTasks(@RequestParam String studentId)`
    获取学员今日任务
  - `public int publishTasks(@RequestBody StudentTaskPublishDTO request)`
    任务发布：向多个学员各发布一条纯文本任务（学管师后台）。
  - `public PaginationResponse<StudentTaskView> pageTasks(StudentTaskQuery query)`
    管理端任务分页列表（发布记录）。
  - `public boolean deleteTask(@RequestParam String id)`
    删除（撤回）一条已发布任务。
  - `public List<StudentTaskView> listMyTasks()`
    学员端：当前登录学员收到的全部任务（按发布时间倒序）。
  - `public StudentTaskCompleteView completeTask(@RequestParam String id)`
    学员端：完成一条任务并结算学习币。

### `api/src/main/java/cn/wisestar/server/api/SubjectApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class SubjectApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  学科管理接口（知识管理板块一级维度）。
  **定位**：管理端「知识管理 → 学科」页面数据源——学科 CRUD； 学科是知识管理三级层级（学科 → 章节 → 小节 → 知识点）的最顶层。
- 方法:
  - `public List<SubjectView> listSubjects()`
    学科列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/subject/list（如 /api/subject/list）。

    **功能**：返回全量学科（sort 升序），每项含该学科下的章节数 chapterCount， 供管理端学科列表与顶部下拉联动使用。

    **返回值结构**：SubjectView 列表。

    **权限**：@PreAuthorize("isAuthenticated()")（登录用户可查看）。
  - `public String addSubject(@RequestBody SubjectRequest request)`
    新增学科。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/subject/create（如 /api/subject/create）。

    **请求参数**：SubjectRequest（@RequestBody JSON： name/code/icon/themeColor/sort）。

    **返回值结构**：新学科 id（String）。
  - `public void updateSubject(@RequestBody SubjectRequest request)`
    更新学科。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/subject/update（如 /api/subject/update）。
  - `public void deleteSubject(@RequestBody SubjectRequest request)`
    删除学科（逻辑删除）。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/subject/delete（如 /api/subject/delete）。

### `api/src/main/java/cn/wisestar/server/api/SystemApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class SystemApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  系统管理接口（SystemApi）。
  **所属模块**：api 模块（Web 接口层，Spring MVC REST Controller）。

  **类职责**：提供系统级管理功能：系统信息查询/更新、AI 设置、角色管理、 权限管理、系统用户管理、岗位管理、部门管理、字典/字典条目管理。是后台管理端 "系统管理"菜单对应的后端接口集合。

  **请求路径前缀**：类级路径为 `${api.prefix`/system}（api.prefix 通常为 /api）， 各方法再追加子路径（如 /api/system/user/list、/api/system/role/list 等）。

  **被谁调用**：前端管理后台的系统管理模块页面：系统信息设置页、AI 设置页、 角色管理页、权限管理页、系统用户管理页、岗位管理页、部门管理页、字典管理页。

  **依赖的服务**：

  - SystemService——系统信息、AI 设置、角色、权限相关业务；
  - UserService——系统用户管理业务；
  - PositionService——岗位管理业务；
  - DeptService——部门管理业务；
  - DictService——字典与字典条目业务；
  - MessageSource——i18n 国际化消息源，用于删除类接口的校验提示文案。

  **数据流概览**：前端 HTTP 请求 → 本类各方法（权限注解校验 + 参数校验）→ 对应的 shared Service 接口方法 → rdbms 模块实现 → MyBatis Mapper → 数据库 → 结果返回。
- 方法:
  - `public SystemInfo getSystemInfo()`
    获取当前系统信息。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/system（如 /api/system）。

    **功能**：返回系统公开配置信息（系统名称、描述、图标、默认语言、版本、 注册开关、验证码开关、版权、备案号、RSA 公钥、AI 是否启用等）。 登录页/注册页/全局展示均依赖此接口（前端用它取 publicKey 做密码 RSA 加密）。

    **请求参数**：无。

    **返回值结构**：SystemInfo（见 shared 模块 DTO，含嵌套的 RegisterInfo、SystemSetting、AiSetting 子结构）。

    **调用的下层 Service**：SystemService#getSystemInfo()。
  - `public SystemInfo.AiSetting getSystemAiSetting()`
    获取系统 AI 设置。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/system/aiSetting（如 /api/system/aiSetting）。

    **功能**：返回 AI 功能设置（是否启用、可用模型列表、提示词、Token）。 安全处理：返回前将 token（AI 平台 API Key）置空，避免敏感凭证泄露给前端。 ai 模块的 SiliconflowChatServiceImpl 会通过 SystemService#getSystemAiSetting 读取同样的配置（包含 token）用于调用大模型 API。

    **请求参数**：无。

    **返回值结构**：`SystemInfo.AiSetting`（enabled、models、prompt、baseUrl；token 恒为 null）。

    **权限**：@PreAuthorize("hasAuthority('system:ai')")——需要 AI 服务设置权限点。

    **调用的下层 Service**：SystemService#getSystemAiSetting()。
  - `public List<AiPromptKeys.PromptMeta> getAiPromptDefaults()`
    获取 AI 分场景提示词目录（含各场景内置默认提示词）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/system/aiPromptDefaults（如 /api/system/aiPromptDefaults）。

    **功能**：返回各 AI 场景的 key、名称、用途说明与内置默认提示词，供「AI 服务设置」页按场景编辑提示词时展示与预填（key 见 shared 常量类 AiPromptKeys：qa/study_daily/study_summary/en_scenario/en_pattern/en_pack）。

    **请求参数**：无。

    **返回值结构**：`List<AiPromptKeys.PromptMeta>`。

    **权限**：@PreAuthorize("hasAuthority('system:ai')")——需要 AI 服务设置权限点。

    **调用的下层 Service**：AiPromptKeys#catalog()（无 DB 访问）。
  - `public AiStatusView getAiStatus()`
    获取 AI 服务配置状态（供仪表盘功能提醒）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/system/aiStatus（如 /api/system/aiStatus）。

    **功能**：返回 AI 服务是否「已配置」的轻量状态（enabled、hasToken、configured、baseUrl、model），不返回 token 等敏感值；configured = enabled 且 token 非空。供 DashboardPage 渲染「AI 接口未配置」提醒板块。

    **请求参数**：无。

    **返回值结构**：`AiStatusView`。

    **权限**：@PreAuthorize("isAuthenticated()")——登录用户可查看配置状态（不含 Token）。

    **调用的下层 Service**：SystemService#getSystemAiSetting()。
  - `public SystemInfo.PracticeStrategy getPracticeStrategy()`
    获取全局出题策略。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/system/practiceStrategy（如 /api/system/practiceStrategy）。

    **功能**：返回全局出题策略（例题/预习题量、专项训练每知识点上限、小节通关分档题量、 章节测试题量与按知识点扩容、防重复滑窗、缺题储备目标）。数据库未配置时返回带默认值的策略对象。

    **请求参数**：无。

    **返回值结构**：`SystemInfo.PracticeStrategy`。

    **权限**：@PreAuthorize("hasAuthority('knowledge:strategy')")。

    **调用的下层 Service**：SystemService#getPracticeStrategy()。
  - `public void updatePracticeStrategy(@RequestBody SystemInfo.PracticeStrategy request)`
    更新全局出题策略。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/practiceStrategy/update（如 /api/system/practiceStrategy/update）。

    **功能**：合并保存全局出题策略（仅覆盖请求中非空的字段并对数值做范围收敛）， 缓存 key='practiceStrategy' 随之失效。

    **请求参数**：SystemInfo.PracticeStrategy（@RequestBody JSON）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('knowledge:strategy')")。

    **调用的下层 Service**：SystemService#updatePracticeStrategy(SystemInfo.PracticeStrategy)。
  - `public void updateSystemInfo(@RequestBody SystemInfoRequest request)`
    更新系统信息。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/update（如 /api/system/update）。

    **功能**：更新系统配置信息（系统名称、描述、图标、语言、注册开关、 验证码开关、版权、备案号、AI 设置含 token/模型/prompt 等）。

    **请求参数**：SystemInfoRequest（@RequestBody JSON）——系统信息更新请求体， 包含 SystemInfo 各字段及嵌套设置对象。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:ai')")——需要 AI 服务设置权限点。

    **调用的下层 Service**：SystemService#updateSystemInfo(SystemInfoRequest)。
  - `public PaginationResponse<RoleView> roles(RoleQuery query)`
    获取系统角色列表。
    **HTTP 方法 + 完整路径**：任意方法 + ${api.prefix}/system/role/list （@RequestMapping 不限定方法，如 /api/system/role/list）。

    **功能**：分页查询系统角色列表（角色名、编码、描述、成员数等）， 供角色管理页表格展示。

    **请求参数**：RoleQuery（分页及筛选条件）。

    **返回值结构**：PaginationResponse（分页包装的角色列表）。

    **权限**：@PreAuthorize("hasAuthority('system:role:list')")——需要该权限点。

    **调用的下层 Service**：SystemService#getRoles(RoleQuery)。
  - `public List<PermissionConsts.Node> permissionTree()`
    获取角色权限树。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/system/permissionTree （如 /api/system/permissionTree）。

    **功能**：返回后台系统按功能模块分组的权限点清单（模块 → 操作点）， 供角色管理页权限树勾选。数据源为静态清单 PermissionConsts， 与后端接口的 @PreAuthorize 权限点一一对应。

    **返回值结构**：List（模块分组树）。

    **权限**：@PreAuthorize("hasAuthority('system:role:list')")——需要角色查看权限点。
  - `public void createRole(@RequestBody RoleRequest request)`
    添加系统角色。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/role/create （如 /api/system/role/create）。

    **功能**：新建一个角色，并绑定角色对应的权限集合。

    **请求参数**：RoleRequest（@RequestBody JSON）——角色名称、编码、 描述、勾选的权限 id 列表等。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:role:create')")。

    **调用的下层 Service**：SystemService#createRole(RoleRequest)。
  - `public void updateRole(@RequestBody RoleRequest request)`
    更新系统角色。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/role/update （如 /api/system/role/update）。

    **功能**：更新角色基本信息及其绑定的权限集合。

    **请求参数**：RoleRequest（@RequestBody JSON，含角色 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:role:update')")。

    **调用的下层 Service**：SystemService#updateRole(RoleRequest)。
  - `public void deleteRole(@RequestBody RoleRequest request)`
    删除系统角色。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/role/delete （如 /api/system/role/delete）。

    **功能**：删除角色。前置保护逻辑（Controller 层完成）：

    - 请求体无 id 直接静默返回；
    - 若当前系统中角色总数 <= 1，则抛出 ValidationException（i18n 消息 system.role.delete.retainOne），提示必须至少保留一个角色。

    **请求参数**：RoleRequest（@RequestBody JSON，含角色 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **异常**：唯一角色时抛 ValidationException，消息源读取国际化文案。

    **权限**：@PreAuthorize("hasAuthority('system:role:delete')")。

    **调用的下层 Service**：SystemService#getRoles(RoleQuery) → SystemService#deleteRole(RoleRequest)。
  - `public List<PermissionView> permissions()`
    获取系统权限列表。
    **HTTP 方法 + 完整路径**：任意方法 + ${api.prefix}/system/permission/list （如 /api/system/permission/list）。

    **功能**：返回系统中全部权限点（菜单/按钮权限树），供角色编辑页勾选权限使用。

    **请求参数**：无。

    **返回值结构**：`List`（权限视图列表，含层级父子关系）。

    **权限**：@PreAuthorize("hasAuthority('system:role:list')")。

    **调用的下层 Service**：SystemService#getPermissions()。
  - `public void extractCodeDiffDbPermissions()`
    比对数据库和代码里面配置的权限。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/system/permission/diff （如 /api/system/permission/diff）。

    **功能**：开发/运维辅助接口——扫描代码中 @PreAuthorize 等注解声明的权限点， 与数据库权限表比对，输出差异（缺失/多余权限），用于排查权限配置不一致问题。

    **请求参数**：无。

    **返回值结构**：无返回值（差异结果由服务层内部日志输出）。

    **权限**：@PreAuthorize("hasRole('admin')")——仅管理员。

    **调用的下层 Service**：SystemService#extractCodeDiffDbPermissions()。
  - `public PaginationResponse<UserView> roles(UserQuery query)`
    系统用户列表。
    **HTTP 方法 + 完整路径**：任意方法 + ${api.prefix}/system/user/list （如 /api/system/user/list）。

    **功能**：分页查询系统全部用户（管理员视角，含用户名、角色、部门、岗位、 状态等），供系统用户管理页表格展示。

    **请求参数**：UserQuery（分页及筛选条件：关键字、角色、部门等）。

    **返回值结构**：PaginationResponse（分页包装的用户列表）。

    **权限**：@PreAuthorize("hasAuthority('system:user:list')")。

    **调用的下层 Service**：UserService#getUsers(UserQuery)。
  - `public void createUser(@RequestBody @Valid UserRequest request)`
    创建系统用户。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/user/create （如 /api/system/user/create）。

    **功能**：管理员新建系统用户（设置用户名、初始密码、角色、部门、岗位等）。

    **请求参数**：UserRequest（@RequestBody JSON，@Valid 校验）——用户信息 + 角色分配。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:user:create')")。

    **调用的下层 Service**：UserService#createUser(UserRequest)。
  - `public void updateUser(@RequestBody @Valid UserRequest request)`
    更新系统用户。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/user/update （如 /api/system/user/update）。

    **功能**：管理员更新用户基本信息（昵称、邮箱、角色、部门、启用状态等）。

    **请求参数**：UserRequest（@RequestBody JSON，@Valid 校验，含用户 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:user:update')")。

    **调用的下层 Service**：UserService#updateUser(UserRequest)。
  - `public void updateUserPosition(@RequestBody @Valid UserRequest request)`
    更新用户岗位信息。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/user/updatePosition （如 /api/system/user/updatePosition）。

    **功能**：单独更新指定用户的岗位绑定（与 updateUser 拆分，便于岗位调整场景）。

    **请求参数**：UserRequest（@RequestBody JSON，@Valid 校验，含用户 id 与岗位 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:user:updatePosition')")。

    **调用的下层 Service**：UserService#updateUserPosition(UserRequest)。
  - `public void deleteUser(@RequestBody UserRequest request)`
    删除用户。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/user/delete （如 /api/system/user/delete）。

    **功能**：按 id 批量删除用户（id 支持逗号分隔多个）。前置保护逻辑：

    - 无 id 直接返回；
    - id 按逗号拆分、trim、去重、过滤空串；
    - 不允许删除自己（id 列表含当前登录用户时抛 i18n 异常 system.user.delete.self）；
    - 删除后系统剩余用户数必须 >= 1（否则抛 system.user.delete.retainOne）。

    **请求参数**：UserRequest（@RequestBody JSON，id 字段可含多个逗号分隔 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **异常**：删除自己/仅剩一个用户时抛 ValidationException（i18n 文案）。

    **权限**：@PreAuthorize("hasAuthority('system:user:delete')")。

    **调用的下层 Service**：UserService#getUsers(UserQuery) → 循环 UserService#deleteUser(String)。
  - `public boolean checkUsernameExist(String username)`
    检查登录名是否存在。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/system/checkUsernameExist （如 /api/system/checkUsernameExist?username=xxx）。

    **功能**：校验用户名是否已被占用，供用户创建/编辑表单做实时重名校验。

    **请求参数**：username（GET 查询参数，登录用户名）。

    **返回值结构**：boolean——true 表示用户名已存在。

    **权限**：@PreAuthorize("hasAuthority('system:user:create')")。

    **调用的下层 Service**：UserService#checkUsernameExist(String)。
  - `public PaginationResponse<PositionView> listPosition(PositionQuery query)`
    查询岗位列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/system/position/list （如 /api/system/position/list）。

    **功能**：分页查询系统岗位列表（岗位名称、编码、状态等），供岗位管理页展示。

    **请求参数**：PositionQuery（分页及筛选条件）。

    **返回值结构**：PaginationResponse。

    **权限**：@PreAuthorize("hasAuthority('system:position:list')")。

    **调用的下层 Service**：PositionService#listPosition(PositionQuery)。
  - `public void addPosition(@RequestBody PositionRequest request)`
    添加岗位。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/position/create （如 /api/system/position/create）。

    **功能**：新建岗位。

    **请求参数**：PositionRequest（@RequestBody JSON，岗位名称/编码等）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:position:create')")。

    **调用的下层 Service**：PositionService#addPosition(PositionRequest)。
  - `public void updatePosition(@RequestBody PositionRequest request)`
    更新岗位信息。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/position/update （如 /api/system/position/update）。

    **功能**：更新岗位基本信息。

    **请求参数**：PositionRequest（@RequestBody JSON，含岗位 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:position:update')")。

    **调用的下层 Service**：PositionService#updatePosition(PositionRequest)。
  - `public void deletePosition(@RequestBody PositionRequest request)`
    删除岗位信息。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/position/delete （如 /api/system/position/delete）。

    **功能**：按 id 删除岗位。

    **请求参数**：PositionRequest（@RequestBody JSON，含岗位 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:position:delete')")。

    **调用的下层 Service**：PositionService#deletePosition(String)（注意传入的是 id）。
  - `public List<DeptView> listDept()`
    获取部门列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/system/dept/list （如 /api/system/dept/list）。

    **功能**：获取部门树（全部部门，含父子层级），供部门管理页及用户编辑页部门选择器使用。

    **请求参数**：无（null 表示查询全部）。

    **返回值结构**：`List`（部门视图树）。

    **权限**：@PreAuthorize("hasAuthority('system:dept:list')")。

    **调用的下层 Service**：DeptService#listDept(null)。
  - `public void addOrg(@RequestBody DeptRequest request)`
    添加部门。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/dept/create （如 /api/system/dept/create）。

    **功能**：新建部门节点（含父部门、排序号等）。

    **请求参数**：DeptRequest（@RequestBody JSON，部门信息）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:dept:create')")。

    **调用的下层 Service**：DeptService#addDept(DeptRequest)。
  - `public void updateOrg(@RequestBody DeptRequest request)`
    更新部门。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/dept/update （如 /api/system/dept/update）。

    **功能**：更新部门名称、上级部门、排序等信息。

    **请求参数**：DeptRequest（@RequestBody JSON，含部门 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:dept:update')")。

    **调用的下层 Service**：DeptService#updateDept(DeptRequest)。
  - `public void deleteOrg(@RequestBody DeptRequest request)`
    删除部门。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/dept/delete （如 /api/system/dept/delete）。

    **功能**：删除部门。前置保护逻辑：无 id 直接返回；若删除前部门总数 <= 1 则抛 i18n 异常 system.dept.delete.retainOne（至少保留一个部门）。

    **请求参数**：DeptRequest（@RequestBody JSON，含部门 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **异常**：仅剩一个部门时抛 ValidationException（i18n 文案）。

    **权限**：@PreAuthorize("hasAuthority('system:dept:delete')")。

    **调用的下层 Service**：DeptService#listDept(null) → DeptService#deleteDept(String)。
  - `public void sortOrg(@RequestBody DeptSortRequest request)`
    部门排序。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/dept/sort （如 /api/system/dept/sort）。

    **功能**：调整部门节点间的排序（同级排序调整，前端拖拽后提交新排序）。

    **请求参数**：DeptSortRequest（@RequestBody JSON，含部门 id 与排序值）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:dept:create')")——复用创建权限。

    **调用的下层 Service**：DeptService#sortDept(DeptSortRequest)。
  - `public PaginationResponse<CommDictView> listDict(CommDictQuery query)`
    获取字典项列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/system/dict/list （如 /api/system/dict/list）。

    **功能**：分页查询系统字典（字典名、编码、描述等），供字典管理页展示。

    **请求参数**：CommDictQuery（分页及筛选条件）。

    **返回值结构**：PaginationResponse。

    **权限**：@PreAuthorize("hasAuthority('system:dict:list')")。

    **调用的下层 Service**：DictService#listDict(CommDictQuery)。
  - `public void addDict(@RequestBody CommDictRequest request)`
    创建字典项。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/dict/create （如 /api/system/dict/create）。

    **功能**：新建一个字典（如"性别""状态"等字典定义）。

    **请求参数**：CommDictRequest（@RequestBody JSON，字典编码/名称等）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:dict:create')")。

    **调用的下层 Service**：DictService#addDict(CommDictRequest)。
  - `public void updateDict(@RequestBody CommDictRequest request)`
    更新字典项。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/dict/update （如 /api/system/dict/update）。

    **功能**：更新字典基本信息。

    **请求参数**：CommDictRequest（@RequestBody JSON，含字典 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:dict:update')")。

    **调用的下层 Service**：DictService#updateDict(CommDictRequest)。
  - `public void deleteDict(@RequestBody CommDictRequest request)`
    删除字典项。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/dict/delete （如 /api/system/dict/delete）。

    **功能**：按 id 删除字典（同时处理其下字典条目的级联，具体由服务层决定）。

    **请求参数**：CommDictRequest（@RequestBody JSON，含字典 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:dict:delete')")。

    **调用的下层 Service**：DictService#deleteDict(String)（传入 id）。
  - `public PaginationResponse<CommDictItemView> listDictItem(CommDictItemQuery query)`
    获取字典条目列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/system/dictItem/list （如 /api/system/dictItem/list）。

    **功能**：分页查询某字典下的具体字典条目（键值对：label/value）， 供字典条目管理页展示。

    **请求参数**：CommDictItemQuery（分页及所属字典过滤条件）。

    **返回值结构**：PaginationResponse。

    **权限**：@PreAuthorize("hasAuthority('system:dictItem:list')")。

    **调用的下层 Service**：DictService#listDictItem(CommDictItemQuery)。
  - `public void createDictItem(@RequestBody CommDictItemRequest request)`
    添加字典条目。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/dictItem/create （如 /api/system/dictItem/create）。

    **功能**：为字典新增一个字典条目（label/value 键值对）。

    **请求参数**：CommDictItemRequest（@RequestBody JSON，所属字典 id + 条目值）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:dictItem:create')")。

    **调用的下层 Service**：DictService#saveOrUpdateDictItem(CommDictItemRequest) （新增与更新复用同一方法，由 id 是否为空区分）。
  - `public void updateItem(@RequestBody CommDictItemRequest request)`
    修改字典条目。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/dictItem/update （如 /api/system/dictItem/update）。

    **功能**：更新字典条目（与 create 共用 saveOrUpdateDictItem，按 id 存在性区分新增/修改）。

    **请求参数**：CommDictItemRequest（@RequestBody JSON，含条目 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:dictItem:update')")。

    **调用的下层 Service**：DictService#saveOrUpdateDictItem(CommDictItemRequest)。
  - `public void importDictItem(CommDictItemRequest request)`
    导入字典条目。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/dictItem/import （如 /api/system/dictItem/import）。

    **功能**：批量导入字典条目（Excel 或 JSON 列表，由服务层解析落库）。

    **请求参数**：CommDictItemRequest（multipart 表单绑定，含导入文件或条目数据）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:dictItem:import')")。

    **调用的下层 Service**：DictService#importDictItem(CommDictItemRequest)。
  - `public void deleteDictItem(@RequestBody CommDictItemRequest request)`
    删除字典条目。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/system/dictItem/delete （如 /api/system/dictItem/delete）。

    **功能**：按 id 删除字典条目。

    **请求参数**：CommDictItemRequest（@RequestBody JSON，含条目 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('system:dictItem:delete')")。

    **调用的下层 Service**：DictService#deleteDictItem(String)（传入 id）。

### `api/src/main/java/cn/wisestar/server/api/TaskApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class TaskApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  今日任务接口（后台布置 + 学员端呈现）。
- 方法:
  - `public List<TaskView> listTasks(@RequestParam(required = false) String taskDate, @RequestParam(required = false) String name)`
    后台任务列表（task:list）。
  - `public void createTask(@RequestBody TaskRequest request)`
    新增任务（task:create）。
  - `public void batchCreateTasks(@RequestBody List<TaskRequest> requests)`
    批量布置任务（同一弹窗一次布置多条，task:create）。
  - `public void updateTask(@RequestBody TaskRequest request)`
    编辑任务（task:update）。
  - `public void deleteTask(@RequestBody TaskRequest request)`
    删除任务（task:delete）。
  - `public List<StudentTaskView> studentTasks(@RequestParam(required = false) String taskDate)`
    学员端当日任务（含完成状态：当日交卷且正确率≥60%）。

### `api/src/main/java/cn/wisestar/server/api/TemplateApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class TemplateApi`
- 注解: @RestController, @RequestMapping, @RequiredArgsConstructor
- **类说明**：
  问卷/问题模板接口（TemplateApi）。
  **所属模块**：api 模块（Web 接口层，Spring MVC REST Controller）。

  **类职责**：提供问卷模板的管理接口：模板分页列表、模板详情、创建/批量创建、 更新、删除，以及"模板广场"的分类与标签查询。

  **请求路径前缀**：类级路径为 `${api.prefix`/template}（api.prefix 通常为 /api）， 各方法再追加子路径（如 /api/template/list、/api/template/listCategory 等）。

  **被谁调用**：前端管理后台：问卷编辑器（从模板新建问卷）、模板管理页、 模板广场页（分类/标签筛选、模板列表）。

  **依赖的服务**：注入 TemplateService（shared 模块接口，rdbms 模块实现）—— 负责模板 CRUD、分类/标签查询、模板选择器等业务。

  **数据流概览**：前端 HTTP 请求 → 本类方法（权限注解）→ TemplateService → rdbms 实现 → 模板 Mapper → 数据库 → 视图 DTO 返回。
- 方法:
  - `public PaginationResponse<TemplateView> listQuestionTemplate(TemplateQuery query)`
    获取模板分页列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/template/list（如 /api/template/list）。

    **功能**：分页查询问卷/问题模板列表（支持按分类、标签、名称筛选）， 供模板管理页与模板广场展示。

    **请求参数**：TemplateQuery（GET 查询参数）——分页 + 筛选条件。

    **返回值结构**：PaginationResponse（分页包装的模板列表）。

    **权限**：@PreAuthorize("hasAuthority('template:list')")。

    **调用的下层 Service**：TemplateService#listTemplate(TemplateQuery)。
  - `public TemplateFilterOptionsView listFilterOptions(TemplateQuery query)`
    获取题目筛选下拉选项。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/template/filter-options（如 /api/template/filter-options）。

    **功能**：返回题库与知识结构中已有的学科、年级、上册/下册、章节、小节、知识点选项，按 subject/grade/term/chapter/section 逐级联动；年级与册别通过题目章节名关联章节结构元数据判定。

    **请求参数**：TemplateQuery（GET 查询参数，取 subject/grade/term/chapter/section）。

    **返回值结构**：TemplateFilterOptionsView（六组去重选项）。

    **权限**：@PreAuthorize("hasAuthority('template:list')")。

    **调用的下层 Service**：TemplateService#listFilterOptions(TemplateQuery)。
  - `public TemplateView getTemplate(TemplateQuery query)`
    获取模板详情。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/template/get（如 /api/template/get?id=xxx）。

    **功能**：按 id 获取单个模板的完整内容（含题目 schema），供模板编辑或 从模板新建问卷时加载。无权限注解（是否要求登录由全局安全规则控制）。

    **请求参数**：TemplateQuery（GET 查询参数，含模板 id）。

    **返回值结构**：TemplateView（模板详情视图，含题目 schema）。

    **调用的下层 Service**：TemplateService#getTemplate(TemplateQuery)。
  - `public String addTemplate(@RequestBody TemplateRequest template)`
    创建模板。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/template/create（如 /api/template/create）。

    **功能**：新建一个问卷/问题模板，返回新模板 id。

    **请求参数**：TemplateRequest（@RequestBody JSON）——模板名称、分类、 标签、题目 schema 等。

    **返回值结构**：String（新模板 id）。

    **权限**：@PreAuthorize("hasAuthority('template:create')")。

    **调用的下层 Service**：TemplateService#addTemplate(TemplateRequest)。
  - `public void batchAddTemplate(@RequestBody List<TemplateRequest> templateRequests)`
    批量创建题目模板。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/template/batchCreate （如 /api/template/batchCreate）。

    **功能**：一次提交多个模板（批量导入题目模板），逐条创建。

    **请求参数**：`List`（@RequestBody JSON 数组）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('template:create')")。

    **调用的下层 Service**：TemplateService#batchAddTemplate(List)。
  - `public void updateTemplate(@RequestBody TemplateRequest template)`
    更新模板。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/template/update（如 /api/template/update）。

    **功能**：更新模板信息与题目 schema。

    **请求参数**：TemplateRequest（@RequestBody JSON，含模板 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('template:update')")。

    **调用的下层 Service**：TemplateService#updateTemplate(TemplateRequest)。
  - `public TemplateDifficultyBatchView batchUpdateDifficulty(@RequestBody TemplateDifficultyBatchRequest request)`
    批量调整题目难度。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/template/batch-update-difficulty（如 /api/template/batch-update-difficulty）。

    **功能**：勾选多题后统一改成简单/中等/困难，同时更新题目顶层 difficulty 与 template.attribute 快照；空选或非法难度返回 400。

    **请求参数**：TemplateDifficultyBatchRequest（ids + difficulty）。

    **返回值结构**：TemplateDifficultyBatchView（updated / failed）。

    **权限**：@PreAuthorize("hasAuthority('template:update')")。

    **调用的下层 Service**：TemplateService#batchUpdateDifficulty(TemplateDifficultyBatchRequest)。
  - `public void deleteTemplate(@RequestBody TemplateRequest request)`
    删除模板。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/template/delete（如 /api/template/delete）。

    **功能**：按 id 删除模板（逻辑删除，由服务层实现）。

    **请求参数**：TemplateRequest（@RequestBody JSON，含模板 id）。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('template:delete')")。

    **调用的下层 Service**：TemplateService#deleteTemplate(TemplateRequest)。
  - `public Set<String> listTemplateCategories(CategoryQuery query)`
    模板广场获取分类。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/template/listCategory （如 /api/template/listCategory）。

    **功能**：返回模板广场页展示的分类集合（按条件过滤后的去重分类列表）， 供分类筛选项使用。

    **请求参数**：CategoryQuery（GET 查询参数，分类筛选条件）。

    **返回值结构**：`Set`（去重分类名集合）。

    **调用的下层 Service**：TemplateService#listTemplateCategories(CategoryQuery)。
  - `public Set<String> getTags(TagQuery query)`
    模板广场获取标签。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/template/listTag（如 /api/template/listTag）。

    **功能**：返回模板广场页展示的标签集合（去重），供标签筛选项使用。

    **请求参数**：TagQuery（GET 查询参数，标签筛选条件）。

    **返回值结构**：`Set`（去重标签集合）。

    **调用的下层 Service**：TemplateService#getTags(TagQuery)。
  - `public Set<String> listTemplateTags()`
    题目管理页获取全部题目标签（「按标签筛选」下拉选项）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/template/listTemplateTag （如 /api/template/listTemplateTag）。

    **功能**：返回普通题型（非 Survey 问卷题）模板使用过的全部标签（去重）， 供题目管理页「按标签筛选」下拉使用；与 /template/list 的 tag 过滤同源，保证能筛到题目。

    **请求参数**：无。

    **返回值结构**：`Set`（去重标签集合，按字典序）。

    **权限**：无 @PreAuthorize 注解（与同处 /listCategory、/listTag 一致）。

    **调用的下层 Service**：TemplateService#listTemplateTags()。

### `api/src/main/java/cn/wisestar/server/api/UserApi.java`
- 包: `cn.wisestar.server.api`
- 类型: `class UserApi`
- 注解: @RestController, @RequiredArgsConstructor, @RequestMapping
- **类说明**：
  用户相关接口（UserApi）。
  **所属模块**：api 模块（Web 接口层，Spring MVC REST Controller）。

  **类职责**：提供用户侧核心接口：登录、登出、注册、当前用户信息、 用户信息更新、注册角色查询、用户导入、我的任务/历史任务查询等。

  **请求路径前缀**：类级路径为 `${api.prefix`}（api.prefix 通常为 /api）， 即该类的所有接口直接挂在 /api 下，无额外类级子路径。

  **被谁调用**：前端登录页（/api/public/login、/api/public/register）、 管理后台用户中心（/api/currentUser、/api/userOverview、/api/user 更新）、 首页任务看板（/api/listUserTask、/api/listHistoryTask）、 用户管理页（/api/importUser）等。

  **依赖的服务/组件**：

  - UserService（shared 模块接口）——用户注册、查询、更新、任务查询等业务逻辑；
  - AuthenticationManager——Spring Security 认证管理器，校验用户名密码；
  - JwtTokenUtil——JWT 令牌生成工具；
  - RSAUtils——RSA 解密工具（登录密码前端 RSA 加密传输，后端解密）；
  - SecurityContextUtils——从 SecurityContext 读取当前登录用户 id；
  - CaptchaService（anji-plus 滑动验证码）——注册等场景的验证码校验（部分流程使用）。

  **认证方式说明**：登录成功后服务端生成 JWT，通过两条通道返回给前端： 1）写入 HttpOnly Cookie（TOKEN_NAME）；2）放在 Authorization 响应头。后续请求携带二者之一即可。
- 方法:
  - `public ResponseEntity login(@RequestBody @Valid AuthRequest request)`
    用户登录。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/public/login（如 /api/public/login）。

    **功能**：校验用户名密码，成功后生成 JWT 令牌并返回。密码流程：前端使用系统 公钥（/api/system 返回的 publicKey）RSA 加密密码明文，后端用 RSAUtils#decrypt 解密得到明文后交给 AuthenticationManager 认证。

    **请求参数**：AuthRequest（@RequestBody JSON，@Valid 校验）—— username（用户名）、password（RSA 密文密码），可能含验证码相关字段。

    **返回值结构**：HTTP 200，无 body；响应头包含：

    - Set-Cookie：TOKEN_NAME=JWT（HttpOnly、path=/）——浏览器自动携带；
    - Authorization：JWT 字符串——非浏览器客户端（App/Postman）取此头使用。

    **异常**：用户名或密码错误（RSA 解密失败、认证失败）统一捕获后抛出 ErrorCodeException(ErrorCode.UsernameOrPasswordError)，由全局异常处理器 转成 401 及错误信息响应。

    **调用的下层组件**：RSAUtils.decrypt → authenticationManager.authenticate → JwtTokenUtil.generateAccessToken(UserTokenView)。

    **数据流**：前端 POST JSON → 本方法 → RSA 解密密码 → AuthenticationManager 认证 （UserDetailsService 查询用户、BCrypt 比对密码）→ 成功取得 UserInfo → 生成 JWT（载荷含 userId）→ 写入 Cookie + Authorization 头返回。
  - `public ResponseEntity logout()`
    用户登出。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/public/logout（如 /api/public/logout）。

    **功能**：清除浏览器端登录 Cookie——将 TOKEN_NAME 的值置空并把 maxAge 设为 0 （立即过期），使浏览器后续不再携带该 Cookie。服务端 JWT 本身无状态，不做失效处理。

    **请求参数**：无。

    **返回值结构**：HTTP 200，仅返回 Set-Cookie（清空令牌）的响应头。
  - `public void register(@RequestBody RegisterRequest request)`
    用户注册。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/public/register（如 /api/public/register）。

    **功能**：创建新用户账号。系统是否开放注册由 SystemInfo.RegisterInfo.registerEnabled 控制，注册时按配置校验强密码规则、可选注册角色等（具体在 UserService.register 内实现）。

    **请求参数**：RegisterRequest（@RequestBody JSON）——用户名、密码、 昵称、邮箱、注册角色等字段。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **异常**：用户名已存在、未开放注册等业务异常由 UserService 抛出 ErrorCodeException，全局异常处理器统一处理。

    **调用的下层 Service**：UserService#register(RegisterRequest)。
  - `public UserInfo currentUser()`
    获取当前登录用户信息。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/currentUser（如 /api/currentUser）。

    **功能**：返回当前登录用户的完整信息（个人信息 + 角色 + 权限等）， 前端登录后拉取用户信息与权限菜单即调用此接口。

    **请求参数**：无（当前用户 id 从 SecurityContext 获取）。

    **返回值结构**：UserInfo（用户信息视图，含 userId、用户名、昵称、 角色列表、权限列表、所属部门/岗位等）。

    **权限**：@PreAuthorize("isAuthenticated()")——需登录。

    **调用的下层 Service**：SecurityContextUtils.getUserId() → UserService#loadUserById(String)。
  - `public UserOverview userOverview()`
    获取当前用户的总览数据。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/userOverview（如 /api/userOverview）。

    **功能**：返回当前登录用户的工作台/首页总览数据（如我创建的问卷数、 我参与的问卷数、待办任务数等统计），供前端首页卡片展示。

    **请求参数**：无。

    **返回值结构**：UserOverview（用户总览统计视图）。

    **权限**：@PreAuthorize("isAuthenticated()")——需登录。

    **调用的下层 Service**：UserService#getUserOverviewData()。
  - `public UserInfo updateUser(@RequestBody UserRequest request)`
    更新当前登录用户的个人信息。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/user（如 /api/user）。

    **功能**：修改当前登录用户的个人资料（昵称、邮箱、头像等）。 安全控制：本接口只允许修改"本人"的信息——Controller 强制把请求体中的 id 覆盖为当前登录用户 id，防止越权修改他人资料。

    **请求参数**：UserRequest（@RequestBody JSON）——需更新的用户资料字段。

    **返回值结构**：更新后的 UserInfo（重新加载用户信息返回）。

    **权限**：@PreAuthorize("hasAuthority('user:update')")——需要该权限点。

    **调用的下层 Service**：SecurityContextUtils.getUserId() → UserService#updateUser(UserRequest) → UserService#loadUserById(String)。
  - `public List<RegisterRoleView> getRegisterRoles()`
    获取注册时可选的角色列表。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/public/listRegisterRole （如 /api/public/listRegisterRole）。

    **功能**：返回开放注册时可供新用户选择的角色列表（公开接口，无需登录）， 供注册页角色下拉框使用。

    **请求参数**：无。

    **返回值结构**：`List`（角色视图列表：角色 id、名称等）。

    **调用的下层 Service**：UserService#getRegisterRoles()。
  - `public void importUser(UserRequest request)`
    导入用户。
    **HTTP 方法 + 完整路径**：POST ${api.prefix}/importUser（如 /api/importUser）。

    **功能**：按 Excel 模板批量导入用户（管理员在用户管理页下载模板、填写后上传导入）， 请求为 multipart 表单（文件 + 参数绑定到 UserRequest）。

    **请求参数**：UserRequest（multipart 表单绑定）——含上传的 Excel 文件流等。

    **返回值结构**：无返回值（HTTP 200 空响应体）。

    **权限**：@PreAuthorize("hasAuthority('home')")——需登录且有 home 权限。

    **调用的下层 Service**：UserService#importUser(UserRequest)。
  - `public PaginationResponse<MyTaskView> myTask(MyTaskQuery query)`
    查询用户任务。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/listUserTask（如 /api/listUserTask）。

    **功能**：分页查询当前登录用户收到的"待办/进行中"任务列表 （例如问卷分发、审批等协同任务），供首页任务看板展示。

    **请求参数**：MyTaskQuery（GET 查询参数）——分页参数 pageNo/pageSize 及任务筛选条件。

    **返回值结构**：PaginationResponse（分页包装： total + 当前页任务列表）。

    **权限**：@PreAuthorize("hasAuthority('home')")——需登录且有 home 权限。

    **调用的下层 Service**：UserService#queryTask(MyTaskQuery)。
  - `public PaginationResponse<MyTaskView> myHistoryTask(MyTaskQuery query)`
    查询历史任务。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/listHistoryTask （如 /api/listHistoryTask）。

    **功能**：分页查询当前登录用户的"已完成/历史"任务列表（与 listUserTask 相对）， 供首页任务看板的历史 Tab 展示。

    **请求参数**：MyTaskQuery（GET 查询参数，同 queryTask）。

    **返回值结构**：PaginationResponse（分页包装）。

    **权限**：无 @PreAuthorize 注解——但 Spring Security 全局规则仍要求登录 （具体由 SecurityConfig 的放行/拦截规则决定）。

    **调用的下层 Service**：UserService#queryHistoryTask(MyTaskQuery)。
  - `public PaginationResponse<UserView> listUser(UserQuery query)`
    分页查询用户列表（管理端：题库分配选学员等场景）。
    **HTTP 方法 + 完整路径**：GET ${api.prefix}/user/list（如 /api/user/list）。

    **功能**：分页查询系统用户（按姓名模糊筛选）， 供管理端「题库分配」页选择学员使用。

    **请求参数**：UserQuery（GET 查询参数）——分页 + name 模糊筛选。

    **返回值结构**：PaginationResponse。

    **权限**：@PreAuthorize("hasAuthority('system:user:list')")。

    **调用的下层 Service**：UserService#getUsers(UserQuery)。
