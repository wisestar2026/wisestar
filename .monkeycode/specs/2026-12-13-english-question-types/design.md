# 初中英语单元测评五类大题改造标准与落地方案

## 1. 改造目标

把人教版初中七、八、九年级 42 个单元的单元测评改造成五类大题，学员端按“整大题”呈现，和图片中的试卷形式一致：

1. 语音辨析
2. 用所给词的适当形式填空
3. 句型转换
4. 汉译英补全
5. 选词填空

核心要求：

- 每个单元的五类大题全部来自本单元词汇、语法、句式。
- 单元测评不再放入单词通关、句式通关的内容。
- 学员端按整卷呈现，一个大题的全部小题放在同一页内，按大题翻页，不按小题拆页。
- 大题标题、指导语、词库、短文只出现一次，不在每道小题里重复。
- 交卷按整卷提交，结果按大题汇总。
- 只开发人教版初中七、八、九年级，共 42 个内容包单元（七上 10、七下 8、八上 8、八下 8、九上 8）。
- 小学三至六年级保持现状。

## 2. 五类题型定义

| 序号 | 题型 | `kind` | 作答形式 | 固定题量 | 判分 |
|---|---|---|---|---|---|
| 一 | 语音辨析 | `pronunciation` | 4 选 1，选出画线部分读音不同的选项 | 2 道大题 × 4 小题 | Radio，选对 100，选错 0 |
| 二 | 词形填空 | `wordform` | 括号给词，按句意写正确形式 | 2 道大题 × 4 小题 | 逐空比较，全对 100，部分对 60，全错 0 |
| 三 | 句型转换 | `rewrite` | 按括号要求改写整句 | 2 道大题 × 4 小题 | 整句比较，变体全对 100，词序错但词全对 60，其余 0 |
| 四 | 汉译英 | `translation` | 中文提示 + 英文骨架 + 多空作答 | 2 道大题 × 4 小题 | 逐空比较，全对 100，部分对 60，全错 0 |
| 五 | 选词填空 | `wordbank` | 方框给词，短文型或句子型填空 | 2 道大题 × 4 空 | 逐空比较，全对 100，部分对 60，全错 0 |

固定合计：

```text
8 + 8 + 8 + 8 + 8 = 40 题
```

五类题型每类固定 2 道大题，共 10 个大题区块，整卷 40 题。每道大题 4 小题；选词填空每道大题 4 空。

## 3. 学员端呈现标准

### 3.1 总体形式

学员端打开单元测评后，看到的是一张完整试卷，五类题型各 2 道大题，共 10 个大题区块：

```text
Unit 1 Happy Holiday 单元测评
已完成 12 / 40

一、语音辨析（第 1 大题 1—4）
指导语：找出画线部分读音与其他三个不同的选项。
1. ( ) A. hotel  B. fresh  C. smell  D. scenery
2. ( ) A. camp   B. anywhere C. landscape D. relax
...

一、语音辨析（第 2 大题 5—8）
5. ( ) A. steam  B. breath C. ready D. bread
...

二、词形填空（第 1 大题 9—12）
指导语：用括号内所给词的适当形式填空。
9. When you talk to Chinese, you shouldn't look ________ (somewhere) else.
...

二、词形填空（第 2 大题 13—16）
...

三、句型转换（第 1 大题 17—20）
指导语：根据要求完成句子，每空一词。
17. I've got some important things to tell you.（改为同义句）
...

三、句型转换（第 2 大题 21—24）
...

四、汉译英（第 1 大题 25—28）
指导语：根据汉语意思补全句子，每空一词。
25. 她是个了不起的人。她总是知道如何让每个人都感到自在。
    She's ____ ____ ____. She always knows how to make ____ comfortable.
...

四、汉译英（第 2 大题 29—32）
...

五、选词填空（第 1 大题 33—36）
词库：love / go / someone / nothing / sleep / nobody / everyone / something / anywhere / visit
Susan 33. _____ on a trip to Qingdao ...
...

五、选词填空（第 2 大题 37—40）
词库：fantastic / towards / I / ancient / guide
37. The teacher is ________ us through the math problems step by step.
...
```

### 3.2 大题一页、不拆小题

这是本次改造的硬标准：

- 一个大题就是一页，标题、指导语、材料、全部小题放在同一页内。
- 语音辨析 1—8 题分成 2 页，每页 4 小题；词形填空、句型转换、汉译英同理各 2 页。
- 选词填空 33—40 题分成 2 页，每页 4 空；词库、短文只在当前大题页出现一次。
- 页面只展示当前大题，通过“上一大题 / 下一大题”翻页；题目再长也由浏览器整体滚动，卡片内部不出现独立滚动条。
- 不提供“上一题 / 下一题”的小题级翻页；只提供大题级翻页和交卷。
- 右侧答题卡按题型分组，组内列出 2 个大题，例如“一、语音辨析 1—4 / 5—8”，点击直接切换到大题页。
- 交卷按钮只放在右侧答题卡底部，不在每道小题下面放交卷按钮。
- 结果页按大题分组展示，先显示大题得分，再展开逐题解析。
- 题干自带“1.”序号时，题卡不再重复渲染该序号。

### 3.3 视觉层级

每个大题块固定结构：

```text
大题标题：一、语音辨析（第 1 大题 1—4）
指导语：找出画线部分读音与其他三个不同的选项。
材料区：词库 / 短文 / 选项组（按题型显示）
小题区：1—4 小题纵向排列
```

视觉要求：

- 大题标题字号大于小题题干，字号层级清楚。
- 指导语使用浅色辅助文字，与题干区分。
- 大题之间留出明显间距，或使用浅色分隔线。
- 词库使用独立方框，词与词用 `/` 分隔。
- 短文使用正常段落排版，空位用 `_____` 标记。
- 语音辨析的画线部分必须用下划线标出，位置与素材一致。
- 词形填空的括号提示词跟在横线后，如 `________ (somewhere)`。
- 句型转换的要求放在题干前或题干后，如“（改为同义句）”；作答区一个单词一个方框，不用整句文本框。
- 汉译英中文提示在上，英文骨架在下，空位直接在横线上逐词输入，一空对应一条横线。
- 选词填空的题号使用原文题号，如 33—40，不从 1 重新编号。

### 3.4 响应式

- 1366×768、1920×1080、100% 缩放下无横向溢出。
- ≤900px 单列，右侧答题卡改为顶部横排或底部抽屉。
- 移动端保持一个大题一个区块，不因屏幕窄而拆成多页。
- 大题标题可吸顶，方便长卷定位；吸顶只吸标题，不遮挡输入框。
- 词库在窄屏自动换行，不出现横向滚动。

### 3.5 作答状态

- 答案按小题 `contentKey` 保存，选词填空按空位保存。
- 顶部进度显示“已完成 X / 40”，按小题计数。
- 答题卡按大题分组显示已答/未答，不显示无分组的一排 1—40。
- 交卷前如有未答题，弹窗提示未答数量，允许继续作答或确认交卷。
- 交卷后进入结果页，结果页按大题分组展示得分与解析。
- 刷新页面默认回到整卷顶部；如需保留作答进度，可做本地草稿，草稿按整卷保存。

## 4. 数据模型标准

### 4.1 题库文件

题库放在：

```text
server/rdbms/src/main/resources/english/skill-questions/
  7a.json
  7b.json
  8a.json
  8b.json
  9a.json
```

每个文件包含多个单元，单元结构：

```json
{
  "version": "人教版",
  "grade": "八年级",
  "term": "上册",
  "units": [
    {
      "unit": "Unit 1 Happy Holiday",
      "sections": []
    }
  ]
}
```

### 4.2 大题结构

每个 `section` 包含：

```json
{
  "sectionKey": "pronunciation-1",
  "kind": "pronunciation",
  "order": 1,
  "title": "一、语音辨析",
  "instruction": "找出画线部分读音与其他三个不同的选项。",
  "questions": []
}
```

字段说明：

- `sectionKey`：单元内唯一，格式 `kind-序号`。
- `kind`：`pronunciation`、`wordform`、`rewrite`、`translation`、`wordbank`。
- `order`：大题顺序 1—10；同一种 `kind` 下固定 2 个大题，题号连续。
- `title`：大题标题。
- `instruction`：指导语。
- `questions`：该大题下的小题。

### 4.3 语音辨析

```json
{
  "id": "sk-pron-8a-u1-01",
  "no": 1,
  "options": [
    { "text": "hotel", "underline": "e" },
    { "text": "fresh", "underline": "e" },
    { "text": "smell", "underline": "e" },
    { "text": "scenery", "underline": "e" }
  ],
  "answer": "D",
  "answerText": "scenery",
  "knowledgePoint": "字母 e 的发音",
  "difficulty": "D1",
  "analysis": "hotel、fresh、smell 中 e 读 /e/；scenery 第一个 e 读 /iː/。",
  "source": "单元语音专练"
}
```

要求：

- `options` 固定 4 个。
- `underline` 保存画线字母或字母组合，前端据此加下划线。
- `answer` 保存选项字母，`answerText` 保存正确选项文本。
- 判分走 Radio，标准答案为选项文本。

### 4.4 词形填空

```json
{
  "id": "sk-form-8a-u1-09",
  "no": 9,
  "stem": "When you talk to Chinese, you shouldn't look ________ (somewhere) else.",
  "baseWord": "somewhere",
  "blanks": [
    { "answer": "anywhere", "accepts": ["anywhere"] }
  ],
  "knowledgePoint": "somewhere / anywhere",
  "difficulty": "D2",
  "analysis": "否定句中用 anywhere，构成 not ... anywhere。",
  "source": "单元语法专练"
}
```

要求：

- 每题 1—2 空。
- 单空用 FillBlank，多空用 MultipleBlank。
- `baseWord` 保存括号里的基础词。
- `accepts` 保存可接受形式，标准答案必须在变体内。
- 判分逐空比较，支持 `@` 多解。

### 4.5 句型转换

```json
{
  "id": "sk-rewrite-8a-u1-17",
  "no": 17,
  "requirement": "改为同义句",
  "stem": "I've got some important things to tell you.",
  "answer": "I've got something important to tell you.",
  "accepts": [
    "I have got something important to tell you."
  ],
  "knowledgePoint": "不定代词",
  "difficulty": "D2",
  "analysis": "some important things 改为 something important；形容词 important 修饰不定代词时后置。",
  "source": "单元语法专练"
}
```

要求：

- 整句单输入框。
- `requirement` 保存括号要求，如“改为同义句”“改为一般疑问句”“改为否定句”。
- `answer` 为标准句，`accepts` 保存可接受变体。
- 判分先精确比较，再比较词序；词序错但词全用对判“不稳定”。

### 4.6 汉译英

```json
{
  "id": "sk-translation-8a-u1-25",
  "no": 25,
  "stemZh": "她是个了不起的人。她总是知道如何让每个人都感到自在。",
  "stem": "She's ____ ____ ____. She always knows how to make ____ comfortable.",
  "blanks": [
    { "answer": "a great person", "accepts": ["someone great"] },
    { "answer": "everyone", "accepts": ["everybody"] }
  ],
  "knowledgePoint": "不定代词",
  "difficulty": "D2",
  "analysis": "第一个空是名词短语，第二个空用 everyone 作 make 的宾语。",
  "source": "单元语法专练"
}
```

要求：

- 中文提示在上，英文骨架在下。
- 每题 1—3 空。
- 每空保存标准答案与可接受变体。
- 判分逐空比较，支持 `@` 多解。

### 4.7 选词填空

选词填空分两种模式：

**短文型 `mode=passage`**

```json
{
  "id": "sk-wordbank-8a-u1-33",
  "no": 33,
  "mode": "passage",
  "title": "Susan's trip to Qingdao",
  "wordBank": [
    "go",
    "something",
    "nobody",
    "someone",
    "love",
    "sleep"
  ],
  "passage": "Susan 33. _____ on a trip to Qingdao last week. She wanted to buy 34. _____ nice for her parents, but 35. _____ was in the shop. Later, 36. _____ helped her choose a gift.",
  "blanks": [
    { "no": 33, "answer": "went" },
    { "no": 34, "answer": "something" },
    { "no": 35, "answer": "nobody" },
    { "no": 36, "answer": "someone" }
  ],
  "knowledgePoint": "不定代词与一般过去时",
  "difficulty": "D3",
  "analysis": "全文用一般过去时；不定代词作主语按单数处理；否定句和 couldn't 后用 any 系列。",
  "source": "单元语法专练"
}
```

**句子型 `mode=sentence`**

```json
{
  "id": "sk-wordbank-8a-u1-37",
  "no": 37,
  "mode": "sentence",
  "wordBank": ["fantastic", "towards", "guide", "ancient", "visit", "love"],
  "sentences": [
    {
      "no": 37,
      "stem": "The teacher is ________ us through the math problems step by step.",
      "answer": "guiding",
      "accepts": ["guiding"]
    },
    {
      "no": 38,
      "stem": "Egypt, an ________ country in the world, has a history of about 7,400 years.",
      "answer": "ancient",
      "accepts": ["ancient"]
    },
    {
      "no": 39,
      "stem": "We are planning to ________ the science museum this weekend.",
      "answer": "visit",
      "accepts": ["visit"]
    },
    {
      "no": 40,
      "stem": "The view from the top of the mountain is ________.",
      "answer": "fantastic",
      "accepts": ["fantastic"]
    }
  ],
  "knowledgePoint": "现在进行时与形容词",
  "difficulty": "D2",
  "analysis": "先判断词性与句子成分，再选词并变形。",
  "source": "单元词汇专练"
}
```

要求：

- `mode` 取 `passage` 或 `sentence`。
- 短文型：一篇短文 4 空，词库 4 词，可加 1—2 个干扰词。
- 句子型：4 个独立句子，每句 1 空，词库 4 词，可加 1—2 个干扰词，一词一空。
- 词库中的词以基础形式给出，答案可以是变形后的形式。
- 题号使用原文题号，如 33—40，不从 1 重新编号。
- 判分逐空比较，支持 `@` 多解。

### 4.8 公共字段

每道小题统一包含：

```text
id            内容键，最终为 skill:<id>
no            题号
knowledgePoint 主知识点
difficulty    D1 / D2 / D3
analysis      解析
source        来源
```

答案变体统一写在 `accepts`，读取时拼成 `answer@alt1@alt2`。

## 5. 接口标准

### 5.1 组卷接口

新增单元测评专用接口：

```http
POST /api/english/student/unit-paper/paper
```

请求：

```json
{
  "version": "人教版",
  "grade": "八年级",
  "term": "上册",
  "unit": "Unit 1 Happy Holiday",
  "questionCount": 40
}
```

响应：

```json
{
  "title": "Unit 1 Happy Holiday 单元测评",
  "total": 40,
  "sections": [
    {
      "sectionKey": "pronunciation-1",
      "kind": "pronunciation",
  "title": "一、语音辨析（第 1 大题）",
      "instruction": "找出画线部分读音与其他三个不同的选项。",
      "questionCount": 4,
      "questions": []
    }
  ]
}
```

说明：

- 新接口只返回 `sections`，前端按大题渲染。
- 原 `/api/english/student/unit-paper` 保留给语法练习、语法学习页题量预览，避免破坏存量功能。
- 小学单元测评继续调用原接口。

### 5.2 交卷接口

```http
POST /api/english/student/unit-paper/submit
```

请求：

```json
{
  "version": "人教版",
  "grade": "八年级",
  "term": "上册",
  "unit": "Unit 1 Happy Holiday",
  "module": "unit",
  "items": [
    {
      "contentKey": "skill:sk-pron-8a-u1-01",
      "answer": { "type": "option", "optionId": "skill:sk-pron-8a-u1-01#3" },
      "changes": 0
    }
  ]
}
```

说明：

- `contentKey` 以 `skill:` 开头。
- 选择题答案走 `option`，填空答案走 `text`，多空用 `|` 分隔。
- 交卷按整卷提交，一次返回整卷报告。

### 5.3 视图字段

`StudentQuestionView` 增加：

```java
private String sectionKey;
private String sectionTitle;
private String sectionInstruction;
private Integer sectionOrder;
private Integer questionOrder;
private Integer sectionQuestionCount;
private Integer sectionQuestionIndex;
private List<String> optionUnderlines;
```

`SurveySchema.Attribute` 增加：

```java
private List<String> blankLabels;
```

说明：

- `sectionKey` 等字段用于前端大题分组。
- `optionUnderlines` 与语音辨析选项一一对应。
- `blankLabels` 保存 33—40 的原文题号。

## 6. 判分标准

### 6.1 语音辨析

- Radio 判分。
- 选对 100 分，选错 0 分。
- 不设部分分。

### 6.2 词形填空

- 逐空比较，忽略大小写、首尾空格、弯引号差异。
- 每空支持 `@` 多解。
- 全部空正确 100 分。
- 部分空正确 60 分。
- 全部空错误 0 分。
- 错因：词性错、时态错、单复数错、拼写错、固定搭配错。

### 6.3 句型转换

- 先做整句归一化比较：小写、弯引号转直引号、压缩空白、去掉末尾标点。
- 命中标准答案或 `accepts` 变体，100 分。
- 词序不同但词全用对，60 分。
- 其余 0 分。
- 错因：词序错、时态错、人称错、否定形式错、答案变体缺失。

### 6.4 汉译英

- 逐空比较，支持 `@` 多解。
- 全部空正确 100 分。
- 部分空正确 60 分。
- 全部空错误 0 分。
- 错因：词义错、词形错、语序错、搭配错、大小写错。

### 6.5 选词填空

- 逐空比较，支持 `@` 多解。
- 全部空正确 100 分。
- 部分空正确 60 分。
- 全部空错误 0 分。
- 错因：选词错、词形错、时态错、单复数错、搭配错。

### 6.6 报告

报告按大题汇总：

```text
一、语音辨析：6 / 8，得分 75
二、词形填空：6 / 8，得分 75
三、句型转换：6 / 8，得分 75
四、汉译英：7 / 8，得分 88
五、选词填空：7 / 8，得分 88
整卷：32 / 40，得分 80
```

结果页先显示大题得分，再展开逐题解析。

## 7. 内容生产标准

### 7.1 覆盖范围

人教版初中 42 个单元：

- 七年级上册：10 个单元。
- 七年级下册：8 个单元。
- 八年级上册：8 个单元。
- 八年级下册：8 个单元。
- 九年级上册：8 个单元。

### 7.2 每单元题量

```text
语音辨析：2 道大题 × 4 小题 = 8
词形填空：2 道大题 × 4 小题 = 8
句型转换：2 道大题 × 4 小题 = 8
汉译英：2 道大题 × 4 小题 = 8
选词填空：2 道大题 × 4 空 = 8
合计：40 题
```

### 7.3 内容来源

- 词汇：`t_english_word` 中本单元词汇。
- 语法：`t_english_grammar` 中本单元语法点。
- 句式：`t_english_sentence` 中本单元句子。

### 7.4 质量要求

- 每个单元五种 `kind` 都存在。
- 每种题型的题量符合上表。
- 语音辨析 4 个选项中三个同音、一个异音，画线位置精确。
- 词形填空每题 1—2 空，基础词在括号内。
- 句型转换题干与原句语义一致，答案变体完整。
- 汉译英中文提示自然，英文骨架留 1—3 空。
- 选词填空每道大题 4 空；短文型每篇 4 空，句子型每组 4 句。
- 同一单元内英文句子不重复。
- 所有题目只使用本单元词汇、语法、句式。
- 解析必须指出语法点或搭配，不写空话。

### 7.6 词汇与语法覆盖

每个单元建立“词汇—语法覆盖矩阵”，尽可能覆盖本单元全部单词和语法点：

```json
"coverage": {
  "words": ["hotel", "fresh", "smell", "scenery", "camp", "anywhere"],
  "grammarPoints": ["不定代词", "一般过去时", "形容词后置"],
  "missingWords": [],
  "missingGrammarPoints": []
}
```

覆盖标准：

- 语法点：本单元 `t_english_grammar` 中的语法点 100% 至少出现在一道题中。
- 单词：本单元 `t_english_word` 中的单词 100% 至少出现在题干、选项、词库或答案中。
- 单元词量超过 40 时，优先用语音辨析选项、选词填空词库、词形填空括号词覆盖，剩余单词登记到 `missingWords` 并人工确认。
- 语法点超过 10 个时，允许多个语法点合并到同一道题，但每个语法点都要有对应小题或解析。
- 覆盖矩阵由生成脚本产出，随题库 JSON 一起提交，便于审核。
- 覆盖率低于 90% 时构建失败；90%—100% 之间需在评审记录中说明原因。

### 7.7 校验脚本

新增 `scripts/validate-skill-questions.mjs`：

- 检查单元是否缺题型。
- 检查每种题型的大题数、小题数。
- 检查语音辨析选项数与画线位置。
- 检查词形填空空位数与基础词。
- 检查答案变体是否包含标准答案。
- 检查选词填空词库与空位数量。
- 检查同一单元英文句子是否重复。
- 校验不通过时构建失败。

## 8. 实施顺序

### Phase 1：后端

- [x] 新增 `english/skill-questions/` 题库文件（八上 Unit 1 样板）。
- [x] 实现技能题库加载与缓存（`EnglishUnitPaperServiceImpl#readSkillBank`）。
- [x] 新增 `EnglishUnitPaperView` 大题响应结构。
- [x] `StudentQuestionView` 增加大题字段与画线字段。
- [x] `SurveySchema.Attribute` 增加 `blankLabels`。
- [x] `EnglishUnitPaperServiceImpl` 增加初中单元测评分支。
- [x] `EnglishBehaviorJudge` 增加 `judgeRewrite`，`judgeBlanks` 支持 `@`。
- [ ] 判分报告增加大题汇总（当前前端按明细大题字段分组）。
- [ ] 后端单测覆盖五种题型（已用接口验证五类判分）。

### Phase 2：前端

- [x] 新增 `EnglishPaperLayout`，按大题渲染。
- [x] `EnglishUnitPracticePage` 改为整卷模式，小学保持原模式。
- [x] `QuestionCard` 支持语音画线、词形填空、选词填空两种模式。
- [x] 答题卡按大题分组。
- [x] 结果页按大题分组。
- [ ] 响应式验证 1366、1920、移动端（已完成构建与样式断点，待浏览器实测）。

### Phase 3：内容

- [x] 八年级上册 Unit 1 样板题（40 题，词汇覆盖 98%）。
- [ ] 八年级上下册全部单元。
- [ ] 七年级上下册全部单元。
- [ ] 九年级上册全部单元。
- [ ] 每册人工抽检 20%。

### Phase 4：体验

- [ ] 选词填空短文内嵌输入框。
- [ ] 词库已用词置灰。
- [ ] 大题得分进度条。
- [ ] 管理端题目预览与编辑入口。

## 9. 验收标准

### 9.1 组卷

- 八年级上册 Unit 1 返回 40 题。
- 包含 5 类题型、10 个大题：语音辨析 2 个、词形填空 2 个、句型转换 2 个、汉译英 2 个、选词填空 2 个。
- 每个大题固定 4 小题（选词填空 4 空），与上表一致。
- 所有 `contentKey` 以 `skill:` 开头。
- 不出现 `sentence:`、`exam:` 等旧题源。
- 小学单元测评返回原结构。

### 9.2 学员端

- 打开单元测评，看到完整试卷的十个大题区块。
- 每个大题的全部小题在同一个区块内。
- 词库、短文只出现一次。
- 不存在小题级“上一题 / 下一题”翻页。
- 右侧答题卡按大题分组。
- 交卷后结果按大题分组。
- 1366、1920、移动端无横向溢出。

### 9.3 判分

- 语音辨析选对 100，选错 0。
- 词形填空 `anywhere`、`scarves`、`especially`、`camping | camp`、`boring | bored` 判对。
- 句型转换 `Nobody else speaks French as well as Betty.` 与 `No one else speaks French as well as Betty.` 判对。
- 汉译英 `a great person` 与 `someone great` 判对。
- 选词填空 `guiding`、`ancient`、`fantastic` 判对。
- 部分正确判 60，全错判 0。

### 9.4 回归

- 小学单元测评。
- 语法练习、语法学习页题量预览。
- 单词通关、句式通关。
- 英语错题本、历史、最高分。
- 管理端英语内容包列表。

### 9.5 构建

```bash
cd /workspace/server
mvn -o -q -pl api -am clean package -DskipTests

cd /workspace/wisestar-client
npm run lint
npm run build
```

## 10. 风险与处理

| 风险 | 影响 | 处理 |
|---|---|---|
| 42 个单元内容量大 | 生产周期长 | 按册分批生成，每册校验后合入 |
| 大题页面变长 | 移动端滚动多 | 大题标题吸顶，答题卡分组跳转，窄屏单列 |
| 语音画线丢失 | 题目失效 | 选项保存 `underline`，前端统一渲染下划线 |
| 答案变体不足 | 误判 | 每题给 1—3 个 `accepts`，校验脚本拦截空变体 |
| 选词填空一空多解 | 判分争议 | 词库与空位唯一对应，答案变体显式登记 |
| 小学功能被误改 | 存量回归 | 用 `isJuniorHigh` 分支隔离 |
| 旧记录与新题源混用 | 历史回放异常 | 内容键统一 `skill:`，旧记录保留原键 |
| 掌握度口径变化 | 老学员进度波动 | 单元测评不写角度，掌握度改造另开任务 |

## 11. 工作量估算

- 后端组卷与判分：2.5 人日。
- 前端整卷大题布局与结果页：3 人日。
- 内容生产：42 单元 × 0.3 人日 ≈ 12.5 人日。
- 校验脚本与人工抽检：2 人日。
- 联调、回归、文档：2 人日。

合计约 22 人日，按“八年级样板 → 八年级全册 → 七年级 → 九年级”分四批上线。
