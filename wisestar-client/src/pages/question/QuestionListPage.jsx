/**
 * QuestionListPage.jsx - 题目管理主页
 *
 * 功能:
 *   1. 全量题目列表（跨所有练习），支持分页、搜索、筛选
 *   2. 新建/编辑题目弹窗（带答案、解析、图片上传）
 *   3. Excel 批量导入题目
 *   4. Excel 批量导出题目
 *   5. 批量删除题目
 *   6. 批量调整题目难度（勾选多题后统一设为简单/中等/困难）
 *   7. 表格中展示题目信息：标题、图片、题型、所属练习、分值、正确答案、标签
 *
 * URL: /questions（理科·数学，lockedSubject="数学"）；/english/questions（英语板块，lockedSubject="英语"）
 * 被谁引用: App.jsx 路由表；MainLayout 侧边栏「题目管理」「英语题目」菜单进入
 *
 * 学科锁定（lockedSubject）:
 *   习题管理→题目管理锁定「数学」，英语板块→英语题目锁定「英语」；
 *   锁定时学科输入框以只读标签展示，查询/导出/新建均强制带上该学科。
 *
 * 筛选维度说明（重点）:
 *   支持"学科 / 年级 / 章节 / 小节 / 难度 / 知识点"六维筛选（加上题型、练习、名称、标签共 10 个条件），
 *   全部通过 GET /api/template/list 的 query 参数下发给后端做 AND 组合查询。
 *   知识点属性字段在题目对象上的来源（两处均可能）:
 *     - 顶层字段: record.subject / record.grade / record.chapter / record.section /
 *       record.knowledgePoint / record.difficulty
 *       （t_template 表字段，QuestionEditModal 保存时写入）
 *     - template.attribute 快照: record.template.attribute.subject 等
 *       （兼容旧数据；表格"知识点"列两者都读，优先顶层字段）
 *
 * 数据流:
 *   加载: fetchData → listTemplate(params) → GET /api/template/list → 渲染表格
 *   新建/编辑: QuestionEditModal → onSave(payload) → createTemplate/updateTemplate
 *   → POST /api/template/create|update → 刷新列表
 *   导入: ImportModal → importTemplate → POST /api/repo/import
 *   导出: handleExport → exportTemplate(全部筛选条件) → GET /api/repo/export?… → 下载 xlsx
 *   （导出内容与当前筛选结果一致，含名称/题型/学科/年级/章节/小节/难度/知识点条件）
 *   删除: deleteTemplate({ids}) → POST /api/template/delete（单个/批量）
 */

import { useState, useEffect, useCallback } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  Table, Space, Button, Input, Select, Typography, Tag, Popconfirm, Modal,
  message, Image, Tooltip,
} from 'antd';
import {
  PlusOutlined, DeleteOutlined, EditOutlined, ImportOutlined,
  ExportOutlined, SearchOutlined, PictureOutlined, CheckCircleOutlined,
  ReloadOutlined,
} from '@ant-design/icons';
import {
  listTemplate, getTemplate, createTemplate, updateTemplate, deleteTemplate, listTemplateTag,
  recalibrateEnglishDifficulty, batchUpdateDifficulty, listTemplateFilterOptions,
} from '../../api/template';
import { listRepo, exportTemplate } from '../../api/repo';
import QuestionEditModal from '../../components/question/QuestionEditModal';
import ImportModal from '../../components/question/ImportModal';
import { EXAM_TYPES, TYPE_LABELS } from '../../utils/questionTypes';
import { extractCorrectAnswers } from '../../utils/practiceHelpers';
import { usePermission } from '../../utils/usePermission';

const { Title, Text } = Typography;

export default function QuestionListPage({ lockedSubject }) {
  const { can } = usePermission();
  // ---- 列表状态 ----
  const [loading, setLoading] = useState(false);
  const [data, setData] = useState([]);   // 当前页题目数据（TemplateView 数组）
  const [total, setTotal] = useState(0);  // 符合条件的题目总数
  const [page, setPage] = useState(1);    // 当前页码
  const pageSize = 20;                    // 每页 15 条（固定）

  // ---- 筛选状态 ----
  // 名称搜索 / 题型 / 练习 三个常规条件
  const [keyword, setKeyword] = useState('');
  const [filterType, setFilterType] = useState(undefined);
  const [filterRepoId, setFilterRepoId] = useState(undefined);
  // 知识点属性筛选: 学科 / 章节 / 小节 / 年级 / 难度 / 知识点
  // lockedSubject 非空时学科固定（习题管理=数学、英语板块=英语），不再展示可编辑学科输入
  const [filterSubject, setFilterSubject] = useState(lockedSubject || undefined);
  const [filterGrade, setFilterGrade] = useState(undefined);
  const [filterTerm, setFilterTerm] = useState(undefined);       // 上册/下册
  const [filterChapter, setFilterChapter] = useState(undefined);
  const [filterSection, setFilterSection] = useState(undefined);
  const [filterDifficulty, setFilterDifficulty] = useState(undefined);
  const [filterKnowledgePoint, setFilterKnowledgePoint] = useState(undefined);
  // 筛选下拉选项（均来自知识结构已有内容，按上级条件联动）
  const [filterOptions, setFilterOptions] = useState({
    subjects: [], grades: [], terms: [], chapters: [], sections: [], knowledgePoints: [],
  });
  const [filterTag, setFilterTag] = useState(undefined);  // 标签筛选（如「含图片」）
  const [filterHasImage, setFilterHasImage] = useState(undefined); // 图片筛选：true 只看带图 / false 只看无图 / undefined 不限
  const [tagOptions, setTagOptions] = useState([]);       // 全部题目标签（供筛选下拉）
  const [repos, setRepos] = useState([]);               // 全量练习列表（供筛选下拉）
  const [allReposCache, setAllReposCache] = useState([]); // 编辑弹窗用的练习列表（全量）

  // ---- 选中行 ----
  const [selectedRowKeys, setSelectedRowKeys] = useState([]);

  // ---- 弹窗状态 ----
  const [editOpen, setEditOpen] = useState(false);   // 新建/编辑弹窗
  const [editRecord, setEditRecord] = useState(null); // 编辑时传入的题目记录（null=新建）

  // 深链：/questions?questionId=xxx 直接打开该题编辑弹窗（举手提醒「去题目管理修改」入口）
  const [searchParams, setSearchParams] = useSearchParams();
  useEffect(() => {
    const questionId = searchParams.get('questionId');
    if (!questionId) return;
    getTemplate({ id: questionId })
      .then((res) => {
        if (res?.data) {
          setEditRecord(res.data);
          setEditOpen(true);
        }
      })
      .catch(() => message.error('题目加载失败'))
      .finally(() => {
        const next = new URLSearchParams(searchParams);
        next.delete('questionId');
        setSearchParams(next, { replace: true });
      });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  const [importOpen, setImportOpen] = useState(false); // Excel 导入弹窗
  const [recalibrating, setRecalibrating] = useState(false);
  // ---- 批量调整难度弹窗 ----
  const [difficultyOpen, setDifficultyOpen] = useState(false);
  const [batchDifficulty, setBatchDifficulty] = useState(undefined);
  const [batchUpdating, setBatchUpdating] = useState(false);

  // ---- 加载练习列表（全量，供筛选下拉 + 编辑弹窗练习选择） ----
  // pageSize=200 一次性拉取，业务上练习数量级不大，够用
  useEffect(() => {
    (async () => {
      try {
        const res = await listRepo({ current: 1, pageSize: 200 });
        const list = res.data?.list || [];
        setRepos(list);
        setAllReposCache(list);
      } catch { /* silent */ }
    })();
  }, []);

  // ---- 加载全部题目标签（供「按标签筛选」下拉） ----
  useEffect(() => {
    (async () => {
      try {
        const res = await listTemplateTag();
        setTagOptions(res.data || []);
      } catch { /* silent */ }
    })();
  }, []);

  // ---- 加载筛选下拉选项（全部来自知识结构已有内容，随上级条件联动） ----
  useEffect(() => {
    let alive = true;
    listTemplateFilterOptions({
      subject: (lockedSubject || filterSubject) || undefined,
      grade: filterGrade || undefined,
      term: filterTerm || undefined,
      chapter: filterChapter || undefined,
      section: filterSection || undefined,
    }).then((res) => {
      if (alive) setFilterOptions(res.data || {});
    }).catch(() => { /* 选项加载失败时保留空下拉，筛选仍可重置 */ });
    return () => { alive = false; };
  }, [lockedSubject, filterSubject, filterGrade, filterTerm, filterChapter, filterSection]);

  // 级联筛选：改上级条件时清空下级，避免出现上级已变、下级仍保留旧值的无效组合
  const handleSubjectChange = (value) => {
    setFilterSubject(value);
    setFilterGrade(undefined);
    setFilterTerm(undefined);
    setFilterChapter(undefined);
    setFilterSection(undefined);
    setFilterKnowledgePoint(undefined);
    setPage(1);
  };
  const handleGradeChange = (value) => {
    setFilterGrade(value);
    setFilterTerm(undefined);
    setFilterChapter(undefined);
    setFilterSection(undefined);
    setFilterKnowledgePoint(undefined);
    setPage(1);
  };
  const handleTermChange = (value) => {
    setFilterTerm(value);
    setFilterChapter(undefined);
    setFilterSection(undefined);
    setFilterKnowledgePoint(undefined);
    setPage(1);
  };
  const handleChapterChange = (value) => {
    setFilterChapter(value);
    setFilterSection(undefined);
    setFilterKnowledgePoint(undefined);
    setPage(1);
  };
  const handleSectionChange = (value) => {
    setFilterSection(value);
    setFilterKnowledgePoint(undefined);
    setPage(1);
  };

  // ---- 加载题目列表 ----
  // 核心查询函数: 把各筛选条件组装进 params 后调用 GET /api/template/list
  // 所有条件都为 AND 关系（由后端 SQL 组合查询）
  const fetchData = useCallback(async (p = page) => {
    setLoading(true);
    try {
      // 题目 ID 精确搜索：题目管理原先只按名称模糊查，无法用 ID 定位
      const kw = keyword.trim();
      if (/^\d{15,20}$/.test(kw)) {
        try {
          const res = await getTemplate({ id: kw });
          const record = res.data;
          setData(record ? [record] : []);
          setTotal(record ? 1 : 0);
        } catch {
          setData([]);
          setTotal(0);
          message.warning('未找到该题目 ID');
        }
        return;
      }
      const params = { current: p, pageSize };
      if (kw) params.name = kw;                                            // 名称模糊搜索
      if (filterType) params.questionType = filterType;                    // 题型过滤
      if (filterRepoId) params.repoId = filterRepoId;                      // 练习过滤
      params.subject = (lockedSubject || filterSubject) || undefined;       // 学科过滤（锁定学科优先）
      if (filterGrade) params.grade = filterGrade;                         // 年级过滤
      if (filterTerm) params.term = filterTerm;                            // 册别过滤（上册/下册）
      if (filterChapter) params.chapter = filterChapter;                   // 章节过滤
      if (filterSection) params.section = filterSection;                   // 小节过滤
      if (filterDifficulty) params.difficulty = filterDifficulty;          // 难度过滤（easy/medium/hard）
      if (filterKnowledgePoint) params.knowledgePoint = filterKnowledgePoint; // 知识点过滤
      if (filterTag) params.tag = filterTag;                               // 标签过滤（如 含图片）
      if (filterHasImage !== undefined) params.hasImage = filterHasImage;  // 图片过滤：true 带图 / false 无图
      const res = await listTemplate(params);
      setData(res.data?.list || []);
      setTotal(res.data?.total || 0);
    } catch {
      message.error('加载题目失败');
    } finally {
      setLoading(false);
    }
  }, [page, keyword, filterType, filterRepoId, filterSubject, filterGrade, filterTerm, filterChapter, filterSection, filterDifficulty, filterKnowledgePoint, filterTag, filterHasImage, lockedSubject]); // eslint-disable-line react-hooks/exhaustive-deps

  // 任一筛选条件 / 页码变化时自动重新拉取（输入框 onChange 同时 setPage(1) 保证从首页开始）
  useEffect(() => { fetchData(page); }, [page, keyword, filterType, filterRepoId, filterSubject, filterGrade, filterTerm, filterChapter, filterSection, filterDifficulty, filterKnowledgePoint, filterTag, filterHasImage, fetchData]);

  // ---- 按年级重算难度（仅英语板块） ----
  const handleRecalibrate = async () => {
    setRecalibrating(true);
    try {
      const res = await recalibrateEnglishDifficulty();
      const r = res?.data || {};
      message.success(`难度重算完成：更新 ${r.updated || 0} 道、跳过 ${r.skipped || 0} 道、失败 ${r.failed || 0} 道`);
      fetchData(1);
    } catch {
      // 拦截器已统一提示
    } finally {
      setRecalibrating(false);
    }
  };

  // ---- 批量调整难度 ----
  // 勾选若干题目后统一设置难度，服务端同步顶层字段与 template.attribute 快照
  const handleBatchDifficulty = async () => {
    if (!batchDifficulty) { message.warning('请选择目标难度'); return; }
    setBatchUpdating(true);
    try {
      const res = await batchUpdateDifficulty({ ids: selectedRowKeys, difficulty: batchDifficulty });
      const r = res?.data || {};
      message.success(`已调整 ${r.updated || 0} 道题目难度${r.failed ? `，失败 ${r.failed} 道` : ''}`);
      setDifficultyOpen(false);
      setBatchDifficulty(undefined);
      setSelectedRowKeys([]);
      fetchData(page);
    } catch {
      // 拦截器已统一提示
    } finally {
      setBatchUpdating(false);
    }
  };

  // ---- 新建 ----
  // editRecord 置 null → 弹窗进入"新建模式"（清空表单）
  const handleCreate = () => {
    setEditRecord(null);
    setEditOpen(true);
  };

  // ---- 编辑 ----
  // editRecord 置为该行记录 → 弹窗进入"编辑模式"（回填表单）
  const handleEdit = (record) => {
    setEditRecord(record);
    setEditOpen(true);
  };

  // ---- 保存回调 ----
  // 由 QuestionEditModal.handleSave 触发，payload 为组装好的 TemplateRequest
  // 有 id → updateTemplate，无 id → createTemplate
  const handleSave = async (payload) => {
    try {
      if (payload.id) {
        await updateTemplate(payload);
        message.success('题目已更新');
      } else {
        await createTemplate(payload);
        message.success('题目已创建');
      }
      setEditOpen(false);
      fetchData(page);
    } catch {
      message.error('保存失败');
    }
  };

  // ---- 删除单个 ----
  // deleteTemplate 统一接收 { ids: [] }，单删也包装成数组
  const handleDelete = async (id) => {
    try {
      await deleteTemplate({ ids: [id] });
      message.success('已删除');
      // 同步清理选中集合，避免删除的行仍留在勾选状态
      setSelectedRowKeys((prev) => prev.filter((k) => k !== id));
      fetchData(page);
    } catch {
      message.error('删除失败');
    }
  };

  // ---- 批量删除 ----
  const handleBatchDelete = async () => {
    if (selectedRowKeys.length === 0) { message.warning('请先选择题目'); return; }
    try {
      await deleteTemplate({ ids: selectedRowKeys });
      message.success(`已删除 ${selectedRowKeys.length} 道题目`);
      setSelectedRowKeys([]);
      fetchData(page);
    } catch {
      message.error('批量删除失败');
    }
  };

  // ---- 导出当前筛选结果 ----
  // 把题目管理页的筛选条件（练习/名称/题型/学科/年级/章节/难度/知识点）全部传给
  // 导出接口，保证导出内容与当前筛选结果一致（后端 exportRepoQuestions 支持这些条件）
  // 数据流: 本页 → exportTemplate(filters) → GET /api/repo/export?… → 浏览器下载 xlsx
  const handleExport = () => {
    exportTemplate({
      repoId: filterRepoId,
      name: keyword.trim() || undefined,
      questionType: filterType,
      subject: (lockedSubject || filterSubject) || undefined,
      grade: filterGrade || undefined,
      chapter: filterChapter || undefined,
      section: filterSection || undefined,
      difficulty: filterDifficulty,
      knowledgePoint: filterKnowledgePoint || undefined,
      tag: filterTag,
    });
    message.info('正在导出...');
  };

  // ---- 导入成功回调 ----
  // 导入完成后回到第 1 页刷新，保证新导入的题目可见
  const handleImportSuccess = () => {
    fetchData(1);
  };

  // ---- 表格列配置 ----
  const columns = [
    { title: '#', width: 50, align: 'center', render: (_, __, idx) => (page - 1) * pageSize + idx + 1 },
    {
      title: '题目', dataIndex: 'name', ellipsis: true,
      render: (text, record) => {
        const attr = record.template?.attribute || {};
        // 答案可能在整题级(attr.examCorrectAnswer)，也可能标记在正确选项子节点上(导入题常见)
        const hasAnswer = (extractCorrectAnswers(record) || []).length > 0;
        const hasAnalysis = !!attr.examAnalysis;
        const hasImages = (attr.examImages || []).length > 0;
        return (
          <Space size={4} wrap>
            <span>{text}</span>
            {hasAnswer && <Tag color="green" style={{ fontSize: 10, lineHeight: '16px' }}>答案</Tag>}
            {hasAnalysis && <Tag color="orange" style={{ fontSize: 10, lineHeight: '16px' }}>解析</Tag>}
            {hasImages && (
              <Tooltip
                title={<Image src={attr.examImages[0]} width={160} />}
                placement="right"
              >
                <Tag color="purple" style={{ fontSize: 10, lineHeight: '16px' }}>
                  <PictureOutlined /> 图
                </Tag>
              </Tooltip>
            )}
          </Space>
        );
      },
    },
    {
      title: '题型', dataIndex: 'questionType', width: 90,
      render: (t) => <Tag>{TYPE_LABELS[t] || t}</Tag>,
    },
    {
      title: '所属练习', dataIndex: 'repoId', width: 120,
      render: (repoId) => {
        const r = repos.find((x) => x.id === repoId);
        return r ? <Tag color="blue">{r.name}</Tag> : <Text type="secondary">未分配</Text>;
      },
    },
    {
      title: '知识点', width: 240,
      // 知识点列: 展示学科/章节/小节/知识点/年级/难度 6 类标签
      // 数据来源优先顶层字段（t_template 表），其次 template.attribute 快照（兼容旧数据）
      render: (_, r) => {
        const subject = r.subject || r.template?.attribute?.subject;
        const grade = r.grade || r.template?.attribute?.grade;
        const chapter = r.chapter || r.template?.attribute?.chapter;
        const section = r.section || r.template?.attribute?.section;
        const kps = r.knowledgePoint || r.template?.attribute?.knowledgePoint || [];
        const difficulty = r.difficulty || r.template?.attribute?.difficulty;
        // 6 项全空时显示占位符 "-"
        if (!subject && !grade && !chapter && !section && kps.length === 0 && !difficulty) {
          return <Text type="secondary">-</Text>;
        }
        return (
          <Space size={4} wrap>
            {/* 学科标签（青色） */}
            {subject && <Tag color="cyan" style={{ fontSize: 10, lineHeight: '16px' }}>{subject}</Tag>}
            {/* 年级标签（紫色） */}
            {grade && <Tag color="purple" style={{ fontSize: 10, lineHeight: '16px' }}>{grade}</Tag>}
            {/* 章节标签（蓝灰色） */}
            {chapter && <Tag color="geekblue" style={{ fontSize: 10, lineHeight: '16px' }}>{chapter}</Tag>}
            {/* 小节标签（金色） */}
            {section && <Tag color="gold" style={{ fontSize: 10, lineHeight: '16px' }}>{section}</Tag>}
            {/* 知识点: 最多展示 2 个，超出显示 "+N"（防止列宽撑爆） */}
            {kps.slice(0, 2).map((kp) => (
              <Tag key={kp} style={{ fontSize: 10, lineHeight: '16px' }}>{kp}</Tag>
            ))}
            {kps.length > 2 && <Tag style={{ fontSize: 10, lineHeight: '16px' }}>+{kps.length - 2}</Tag>}
            {/* 难度标签: 简单=绿 / 中等=橙 / 困难=红 */}
            {difficulty && (
              <Tag color={difficulty === 'hard' ? 'red' : difficulty === 'medium' ? 'orange' : 'green'}
                style={{ fontSize: 10, lineHeight: '16px' }}>
                {difficulty === 'easy' ? '简单' : difficulty === 'medium' ? '中等' : '困难'}
              </Tag>
            )}
          </Space>
        );
      },
    },
    {
      title: '正确答案', width: 140, render: (_, r) => {
        const correct = r.template?.attribute?.examCorrectAnswer;
        // 多项填空答案以 | 分隔多个空位，拆开逐个展示
        if (r.questionType === 'MultipleBlank' && correct) {
          return (
            <Space size={2} wrap>
              {String(correct).split('|').map((p, i) => (
                <Tag key={i} color="green" style={{ fontSize: 10, lineHeight: '16px' }}>
                  空{i + 1}: {String(p || '空').replace(/@/g, '或')}
                </Tag>
              ))}
            </Space>
          );
        }
        // 整题级优先；缺省回退选项级答案（导入题的正确答案标记在正确选项子节点上）
        const answers = extractCorrectAnswers(r);
        if (!answers?.length) return <Text type="secondary">-</Text>;
        return (
          <Space size={2} wrap>
            {answers.map((a, i) => (
              <Tag key={i} color="green" icon={i === 0 ? <CheckCircleOutlined /> : undefined}>{a}</Tag>
            ))}
          </Space>
        );
      },
    },
    {
      title: '标签', dataIndex: 'tag', width: 160,
      render: (tags) => {
        if (!tags?.length) return '-';
        return tags.slice(0, 3).map((t) => <Tag key={t} color="blue" style={{ fontSize: 11 }}>{t}</Tag>);
      },
    },
    {
      title: '操作', width: 120, fixed: 'right',
      render: (_, record) => (
        <Space size="small">
          {can('template:update') && (
            <Button size="small" type="link" icon={<EditOutlined />} onClick={() => handleEdit(record)}>
              编辑
            </Button>
          )}
          {can('template:delete') && (
            <Popconfirm title="确定删除？" onConfirm={() => handleDelete(record.id)} okText="删除" cancelText="取消">
              <Button size="small" type="link" danger icon={<DeleteOutlined />}>删除</Button>
            </Popconfirm>
          )}
        </Space>
      ),
    },
  ];

  return (
    <div>
      {/* ---- 页面标题 ---- */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16 }}>
        <Title level={4} style={{ margin: 0 }}>{lockedSubject ? `${lockedSubject}题目` : '题目管理'}</Title>
        <Space>
          <Button icon={<ImportOutlined />} onClick={() => setImportOpen(true)}>Excel 导入</Button>
          <Button icon={<ExportOutlined />} onClick={handleExport}>导出</Button>
          {lockedSubject === '英语' && can('template:update') && (
            <Popconfirm
              title="按年级重算英语题目难度？"
              description="按题型与内容复杂度重新打难度标签，缺少英文内容的题目会计入跳过"
              onConfirm={handleRecalibrate}
            >
              <Button icon={<ReloadOutlined />} loading={recalibrating}>重算难度</Button>
            </Popconfirm>
          )}
          {can('template:create') && (
            <Button type="primary" icon={<PlusOutlined />} onClick={handleCreate}>新建题目</Button>
          )}
        </Space>
      </div>

      {/* ---- 筛选栏 ---- */}
      {/* 各筛选条件 + 重置 + 批量删除；所有 Input/Select onChange 都同时 setPage(1)，
          保证筛选生效后回到第 1 页（避免停在无数据的深页码） */}
      <div style={{ display: 'flex', gap: 12, marginBottom: 12, flexWrap: 'wrap', alignItems: 'center' }}>
        {/* 名称 / 题目ID 搜索 */}
        <Input
          prefix={<SearchOutlined />}
          placeholder="搜索题目名称或题目ID"
          value={keyword}
          onChange={(e) => { setKeyword(e.target.value); setPage(1); }}
          style={{ width: 240 }}
          allowClear
        />
        {/* 按题型筛选 */}
        <Select
          value={filterType}
          onChange={(v) => { setFilterType(v); setPage(1); }}
          placeholder="按题型筛选"
          allowClear
          style={{ width: 140 }}
          options={EXAM_TYPES.map((t) => ({ label: t.label, value: t.value }))}
        />
        {/* 按练习筛选 */}
        <Select
          value={filterRepoId}
          onChange={(v) => { setFilterRepoId(v); setPage(1); }}
          placeholder="按练习筛选"
          allowClear
          style={{ width: 180 }}
          options={repos.map((r) => ({ label: r.name, value: r.id }))}
        />
        {/* 学科筛选（六维筛选之一）；锁定学科的页面以只读标签展示，避免误改 */}
        {lockedSubject ? (
          <Tag color="cyan" style={{ margin: 0, padding: '4px 10px' }}>学科：{lockedSubject}</Tag>
        ) : (
          <Select
            value={filterSubject}
            onChange={handleSubjectChange}
            placeholder="学科"
            allowClear
            showSearch
            optionFilterProp="label"
            style={{ width: 120 }}
            options={filterOptions.subjects.map((v) => ({ label: v, value: v }))}
          />
        )}
        {/* 年级筛选（六维筛选之一，选项来自章节结构） */}
        <Select
          value={filterGrade}
          onChange={handleGradeChange}
          placeholder="年级"
          allowClear
          showSearch
          optionFilterProp="label"
          style={{ width: 120 }}
          options={filterOptions.grades.map((v) => ({ label: v, value: v }))}
        />
        {/* 册别筛选（上册/下册，经章节结构 term 判定） */}
        <Select
          value={filterTerm}
          onChange={handleTermChange}
          placeholder="册别"
          allowClear
          style={{ width: 110 }}
          options={filterOptions.terms.map((v) => ({ label: v, value: v }))}
        />
        {/* 章节筛选（六维筛选之一，随学科/年级/册别联动） */}
        <Select
          value={filterChapter}
          onChange={handleChapterChange}
          placeholder="章节"
          allowClear
          showSearch
          optionFilterProp="label"
          style={{ width: 180 }}
          options={filterOptions.chapters.map((v) => ({ label: v, value: v }))}
        />
        {/* 小节筛选（六维筛选之一，随章节联动） */}
        <Select
          value={filterSection}
          onChange={handleSectionChange}
          placeholder="小节"
          allowClear
          showSearch
          optionFilterProp="label"
          style={{ width: 180 }}
          options={filterOptions.sections.map((v) => ({ label: v, value: v }))}
        />
        {/* 难度筛选（六维筛选之一） */}
        <Select
          value={filterDifficulty}
          onChange={(v) => { setFilterDifficulty(v); setPage(1); }}
          placeholder="难度"
          allowClear
          style={{ width: 100 }}
          options={[
            { label: '简单', value: 'easy' },
            { label: '中等', value: 'medium' },
            { label: '困难', value: 'hard' },
          ]}
        />
        {/* 知识点筛选（六维筛选之一，随小节联动） */}
        <Select
          value={filterKnowledgePoint}
          onChange={(value) => { setFilterKnowledgePoint(value); setPage(1); }}
          placeholder="知识点"
          allowClear
          showSearch
          optionFilterProp="label"
          style={{ width: 220 }}
          options={filterOptions.knowledgePoints.map((v) => ({ label: v, value: v }))}
        />
        {/* 标签筛选（如「含图片」），选项来自全部题目标签 */}
        <Select
          value={filterTag}
          onChange={(v) => { setFilterTag(v); setPage(1); }}
          placeholder="按标签筛选"
          allowClear
          showSearch
          optionFilterProp="label"
          style={{ width: 140 }}
          options={tagOptions.map((t) => ({ label: t, value: t }))}
        />
        {/* 图片筛选：只看带配图 / 无配图的题目（配图存于 attribute.examImages） */}
        <Select
          value={filterHasImage}
          onChange={(v) => { setFilterHasImage(v); setPage(1); }}
          placeholder="图片"
          allowClear
          style={{ width: 110 }}
          options={[
            { label: '带图片', value: true },
            { label: '无图片', value: false },
          ]}
        />
        {/* 重置: 清空全部筛选条件并回到第 1 页 */}
        <Button icon={<ReloadOutlined />} onClick={() => {
          setKeyword(''); setFilterType(undefined); setFilterRepoId(undefined);
          setFilterSubject(lockedSubject || undefined); setFilterGrade(undefined); setFilterTerm(undefined);
          setFilterChapter(undefined); setFilterSection(undefined);
          setFilterDifficulty(undefined); setFilterKnowledgePoint(undefined); setFilterTag(undefined);
          setFilterHasImage(undefined);
          setPage(1);
        }}>
          重置
        </Button>

        {/* 批量操作 */}
          {selectedRowKeys.length > 0 && can('template:update') && (
            <Button
              icon={<EditOutlined />}
              onClick={() => { setBatchDifficulty(undefined); setDifficultyOpen(true); }}
            >
              批量调整难度 ({selectedRowKeys.length})
            </Button>
          )}
          {selectedRowKeys.length > 0 && can('template:delete') && (
            <Popconfirm
              title={`确定删除选中的 ${selectedRowKeys.length} 道题目？`}
              onConfirm={handleBatchDelete}
              okText="删除" cancelText="取消"
            >
              <Button danger icon={<DeleteOutlined />}>
                批量删除 ({selectedRowKeys.length})
              </Button>
            </Popconfirm>
          )}
      </div>

      {/* ---- 数据表格 ---- */}
      <Table
        columns={columns}
        dataSource={data}
        rowKey="id"
        loading={loading}
        size="small"
        rowSelection={{
          selectedRowKeys,
          onChange: setSelectedRowKeys,
        }}
        pagination={{
          current: page,
          total,
          pageSize,
          showTotal: (t) => `共 ${t} 道题目`,
          showSizeChanger: false,
          onChange: (p) => setPage(p),
        }}
        scroll={{ x: 900, y: 'calc(100vh - 420px)' }}
      />

      {/* ---- 新建/编辑弹窗 ---- */}
      <QuestionEditModal
        open={editOpen}
        onCancel={() => setEditOpen(false)}
        onSave={handleSave}
        record={editRecord}
        repos={allReposCache}
        defaultSubject={lockedSubject}
      />

      {/* ---- 批量调整难度弹窗 ---- */}
      <Modal
        open={difficultyOpen}
        title="批量调整题目难度"
        okText="应用"
        cancelText="取消"
        confirmLoading={batchUpdating}
        onOk={handleBatchDifficulty}
        onCancel={() => { setDifficultyOpen(false); setBatchDifficulty(undefined); }}
      >
        <Space direction="vertical" size={12} style={{ width: '100%' }}>
          <span>将选中的 {selectedRowKeys.length} 道题目难度统一设置为：</span>
          <Select
            value={batchDifficulty}
            onChange={setBatchDifficulty}
            placeholder="选择难度"
            style={{ width: '100%' }}
            options={[
              { label: '简单', value: 'easy' },
              { label: '中等', value: 'medium' },
              { label: '困难', value: 'hard' },
            ]}
          />
        </Space>
      </Modal>

      {/* ---- 导入弹窗 ---- */}
      <ImportModal
        open={importOpen}
        onCancel={() => setImportOpen(false)}
        onSuccess={handleImportSuccess}
        repos={repos}
      />
    </div>
  );
}
