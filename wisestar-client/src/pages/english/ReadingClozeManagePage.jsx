/**
 * ReadingClozeManagePage.jsx - 英语阅读理解 / 完形填空后台管理页
 *
 * 功能（URL: /english/reading-cloze，权限复用 english:word:ai）:
 *   1. 按 版本/年级/册别/单元 生成阅读（每篇 4 题）或完形（每篇 15 空），生成结果直接固化
 *   2. 列表查看已有阅读/完形内容，按篇数摘要展示
 *   3. JSON 编辑整篇内容并保存，可清空某一类内容
 *
 * 学员端读取 t_english_scenario_pack.reading_content / cloze_content，不再实时调用 AI。
 */

import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Card, Button, Select, Space, Table, Tag, Modal, Typography, Input,
  Radio, message, Popconfirm, Alert,
} from 'antd';
import {
  ThunderboltOutlined, EditOutlined,
  DeleteOutlined, ReloadOutlined,
} from '@ant-design/icons';
import {
  listScenarioPacks, getScenarioPackDetail, saveScenarioPack,
  listScenarioPackUnits, generateReading, generateCloze,
} from '../../api/scenarioPack';
import {
  gradeOptionsOfVersion, versionOptionsOfGrade, gradeAfterVersion, versionAfterGrade,
} from '../../utils/englishOptions';

const TERMS = ['上册', '下册'];
const FALLBACK_UNITS = ['Unit 1', 'Unit 2', 'Unit 3', 'Unit 4', 'Unit 5', 'Unit 6', 'Unit 7', 'Unit 8'];

const { Paragraph } = Typography;

const dataOf = (res) => res?.data;

const TYPE_META = {
  reading: { label: '阅读理解', api: generateReading, unitLabel: '篇', max: 5, defaultCount: 5 },
  cloze: { label: '完形填空', api: generateCloze, unitLabel: '篇', max: 3, defaultCount: 2 },
};

/** 解析内容 JSON，返回 articles 数组 */
function parseArticles(content) {
  if (!content) return [];
  try {
    const obj = JSON.parse(content);
    return Array.isArray(obj?.articles) ? obj.articles : [];
  } catch {
    return [];
  }
}

/** 生成内容摘要（标题、题数/空数） */
function summarize(articles, type) {
  return articles.map((article, index) => {
    const no = article.articleNo ?? index + 1;
    const count = type === 'reading'
      ? (Array.isArray(article.questions) ? article.questions.length : 0)
      : (Array.isArray(article.blanks) ? article.blanks.length : 0);
    return {
      key: `${no}-${index}`,
      articleNo: no,
      title: article.title || `第 ${no} 篇`,
      count,
      source: article.source || '',
    };
  });
}

export default function ReadingClozeManagePage() {
  const [type, setType] = useState('reading');
  const [version, setVersion] = useState('');
  const [grade, setGrade] = useState('');
  const [term, setTerm] = useState('');
  const [unit, setUnit] = useState('');
  const [unitOptions, setUnitOptions] = useState(FALLBACK_UNITS);

  const [generating, setGenerating] = useState(false);
  const [generateCount, setGenerateCount] = useState(TYPE_META.reading.defaultCount);

  const [list, setList] = useState([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(10);
  const [loadingList, setLoadingList] = useState(false);

  const [editing, setEditing] = useState(null);
  const [editorValue, setEditorValue] = useState('');
  const [saving, setSaving] = useState(false);

  const meta = TYPE_META[type];
  const paramsReady = version && grade && term && unit;

  const loadUnits = useCallback(async () => {
    if (!version || !grade || !term) {
      setUnitOptions(FALLBACK_UNITS);
      return;
    }
    try {
      const res = await listScenarioPackUnits({ version, grade, term });
      const units = dataOf(res) || [];
      setUnitOptions(units.length ? units : FALLBACK_UNITS);
    } catch {
      setUnitOptions(FALLBACK_UNITS);
    }
  }, [version, grade, term]);

  useEffect(() => {
    loadUnits();
  }, [loadUnits]);

  const loadList = useCallback(async (cur = 1, size = 10, nextType = type) => {
    setLoadingList(true);
    try {
      const params = { current: cur, pageSize: size, contentType: nextType };
      if (version) params.version = version;
      if (grade) params.grade = grade;
      if (term) params.term = term;
      if (unit) params.unit = unit;
      const res = await listScenarioPacks(params);
      const data = dataOf(res);
      setList(data?.list || []);
      setTotal(data?.total || 0);
    } catch {
      // 拦截器已统一提示
    } finally {
      setLoadingList(false);
    }
  }, [type, version, grade, term, unit]);

  useEffect(() => {
    loadList(page, pageSize, type);
  }, [page, pageSize, type, version, grade, term, unit, loadList]);

  const handleTypeChange = (nextType) => {
    setType(nextType);
    setGenerateCount(TYPE_META[nextType].defaultCount);
    setPage(1);
  };

  const handleGenerate = async () => {
    if (!paramsReady) {
      message.warning('请选择教材版本、年级、册别与单元');
      return;
    }
    setGenerating(true);
    try {
      const res = await meta.api({
        version, grade, term, unit, count: generateCount,
      });
      const articles = dataOf(res) || [];
      message.success(`已生成 ${articles.length} 篇${meta.label}并固化`);
      loadList(1, pageSize, type);
    } catch {
      // 拦截器已统一提示
    } finally {
      setGenerating(false);
    }
  };

  const openEditor = async (row) => {
    try {
      const res = await getScenarioPackDetail(row.id);
      const detail = dataOf(res);
      const content = type === 'reading' ? detail?.readingContent : detail?.clozeContent;
      setEditing(detail);
      setEditorValue(content || '');
    } catch {
      // 拦截器已统一提示
    }
  };

  const handleSave = async () => {
    if (!editing) return;
    let content;
    try {
      content = editorValue.trim();
      if (content) {
        const parsed = JSON.parse(content);
        if (!Array.isArray(parsed?.articles)) {
          throw new Error('JSON 必须包含 articles 数组');
        }
      }
    } catch (e) {
      message.error(`内容 JSON 格式不正确：${e.message}`);
      return;
    }
    setSaving(true);
    try {
      const payload = {
        version: editing.version,
        grade: editing.grade,
        term: editing.term,
        unit: editing.unit,
      };
      if (type === 'reading') payload.readingContent = content;
      else payload.clozeContent = content;
      await saveScenarioPack(payload);
      message.success(`已保存${meta.label}内容`);
      setEditing(null);
      loadList(page, pageSize, type);
    } catch {
      // 拦截器已统一提示
    } finally {
      setSaving(false);
    }
  };

  const handleClear = async (row) => {
    try {
      const payload = {
        version: row.version,
        grade: row.grade,
        term: row.term,
        unit: row.unit,
      };
      if (type === 'reading') payload.readingContent = '';
      else payload.clozeContent = '';
      await saveScenarioPack(payload);
      message.success(`已清空该单元${meta.label}`);
      loadList(page, pageSize, type);
    } catch {
      // 拦截器已统一提示
    }
  };

  const articleSummary = useMemo(
    () => summarize(parseArticles(editorValue), type),
    [editorValue, type],
  );

  const columns = [
    { title: '版本', dataIndex: 'version', width: 90 },
    { title: '年级', dataIndex: 'grade', width: 80 },
    { title: '册别', dataIndex: 'term', width: 70 },
    { title: '单元', dataIndex: 'unit', width: 170, ellipsis: true },
    {
      title: meta.unitLabel + '数',
      width: 80,
      render: (_, row) => (
        <Tag color={type === 'reading' ? 'blue' : 'purple'}>
          {type === 'reading' ? (row.readingCount ?? 0) : (row.clozeCount ?? 0)}
        </Tag>
      ),
    },
    {
      title: '更新时间',
      dataIndex: 'createAt',
      width: 160,
      render: (v) => (v ? String(v).replace('T', ' ').slice(0, 19) : '-'),
    },
    {
      title: '操作',
      width: 180,
      render: (_, row) => (
        <Space>
          <Button size="small" icon={<EditOutlined />} onClick={() => openEditor(row)}>编辑</Button>
          <Popconfirm
            title={`确认清空该单元${meta.label}？`}
            description="只清空当前类型内容，不影响单词/句式情景。"
            onConfirm={() => handleClear(row)}
          >
            <Button size="small" danger icon={<DeleteOutlined />}>清空</Button>
          </Popconfirm>
        </Space>
      ),
    },
  ];

  return (
    <div style={{ maxWidth: 1280, margin: '0 auto', padding: 20 }}>
      <Card
        title="英语阅读 / 完形内容管理"
        extra={<ThunderboltOutlined style={{ fontSize: 20 }} />}
        style={{ marginBottom: 16 }}
      >
        <Space wrap style={{ marginBottom: 12 }}>
          <Radio.Group
            value={type}
            onChange={(e) => handleTypeChange(e.target.value)}
            optionType="button"
            options={[
              { value: 'reading', label: '阅读理解' },
              { value: 'cloze', label: '完形填空' },
            ]}
          />
          <Select
            placeholder="教材版本"
            allowClear
            style={{ width: 140 }}
            value={version || undefined}
            onChange={(v) => {
              const nv = v || '';
              setVersion(nv);
              setGrade((g) => gradeAfterVersion(nv, g));
            }}
            options={versionOptionsOfGrade(grade)}
          />
          <Select
            placeholder="年级"
            allowClear
            style={{ width: 120 }}
            value={grade || undefined}
            onChange={(v) => {
              const ng = v || '';
              setGrade(ng);
              setVersion((prev) => versionAfterGrade(prev, ng));
            }}
            options={gradeOptionsOfVersion(version)}
          />
          <Select
            placeholder="册别"
            allowClear
            style={{ width: 100 }}
            value={term || undefined}
            onChange={(v) => setTerm(v || '')}
            options={TERMS.map((v) => ({ value: v, label: v }))}
          />
          <Select
            placeholder="单元"
            allowClear
            style={{ width: 200 }}
            value={unit || undefined}
            onChange={(v) => setUnit(v || '')}
            options={unitOptions.map((v) => ({ value: v, label: v }))}
          />
          <Select
            style={{ width: 100 }}
            value={generateCount}
            onChange={setGenerateCount}
            options={Array.from({ length: meta.max }, (_, i) => ({ value: i + 1, label: `${i + 1} 篇` }))}
          />
          <Button
            type="primary"
            icon={<ThunderboltOutlined />}
            loading={generating}
            disabled={!paramsReady}
            onClick={handleGenerate}
          >
            生成并固化
          </Button>
        </Space>
        <Alert
          type="info"
          showIcon
          title={`生成会整体覆盖该单元已有的${meta.label}内容；如需微调，请在列表中点「编辑」修改 JSON。阅读每篇固定 4 题，完形每篇固定 15 空。`}
        />
        {!paramsReady && (
          <Alert style={{ marginTop: 8 }} type="warning" showIcon title="请先选择教材版本、年级、册别与单元再生成。" />
        )}
      </Card>

      <Card
        title={`${meta.label}内容包`}
        extra={<Button icon={<ReloadOutlined />} onClick={() => loadList(page, pageSize, type)}>刷新</Button>}
      >
        <Space style={{ marginBottom: 12 }} wrap>
          <Select
            placeholder="版本筛选"
            allowClear
            style={{ width: 130 }}
            value={version || undefined}
            onChange={(v) => {
              const nv = v || '';
              setVersion(nv);
              setGrade((g) => gradeAfterVersion(nv, g));
              setPage(1);
            }}
            options={versionOptionsOfGrade(grade)}
          />
          <Select
            placeholder="年级筛选"
            allowClear
            style={{ width: 110 }}
            value={grade || undefined}
            onChange={(v) => {
              const ng = v || '';
              setGrade(ng);
              setVersion((prev) => versionAfterGrade(prev, ng));
              setPage(1);
            }}
            options={gradeOptionsOfVersion(version)}
          />
          <Select
            placeholder="册别筛选"
            allowClear
            style={{ width: 100 }}
            value={term || undefined}
            onChange={(v) => { setTerm(v || ''); setPage(1); }}
            options={TERMS.map((v) => ({ value: v, label: v }))}
          />
          <Select
            placeholder="单元筛选"
            allowClear
            style={{ width: 180 }}
            value={unit || undefined}
            onChange={(v) => { setUnit(v || ''); setPage(1); }}
            options={unitOptions.map((v) => ({ value: v, label: v }))}
          />
        </Space>
        <Table
          rowKey="id"
          size="middle"
          loading={loadingList}
          columns={columns}
          dataSource={list}
          pagination={{
            current: page,
            pageSize,
            total,
            showSizeChanger: false,
            onChange: (cur, size) => {
              setPage(cur);
              setPageSize(size);
              loadList(cur, size, type);
            },
          }}
        />
      </Card>

      <Modal
        title={`编辑${meta.label}内容 · ${editing?.unit || ''}`}
        open={Boolean(editing)}
        onCancel={() => setEditing(null)}
        onOk={handleSave}
        okText="保存"
        confirmLoading={saving}
        width={960}
        destroyOnClose
      >
        {editing && (
          <>
            <Alert
              type="info"
              showIcon
              style={{ marginBottom: 12 }}
              title={type === 'reading'
                ? 'JSON 结构：{"articles":[{"articleNo":1,"title":"","passage":"","passageZh":"","questions":[{"stem":"","options":["","","",""],"answerIndex":0,"explanation":""}]}]}'
                : 'JSON 结构：{"articles":[{"articleNo":1,"title":"","passage":"含 {{1}}~{{15}} 空位","passageZh":"","blanks":[{"no":1,"options":["","","",""],"answerIndex":0,"explanation":""}]}]}'}
            />
            {articleSummary.length > 0 && (
              <Space wrap style={{ marginBottom: 8 }}>
                {articleSummary.map((a) => (
                  <Tag key={a.key} color={type === 'reading' ? 'blue' : 'purple'}>
                    第 {a.articleNo} 篇 · {a.title} · {a.count} {type === 'reading' ? '题' : '空'}
                  </Tag>
                ))}
              </Space>
            )}
            <Input.TextArea
              value={editorValue}
              onChange={(e) => setEditorValue(e.target.value)}
              autoSize={{ minRows: 18, maxRows: 28 }}
              spellCheck={false}
              style={{ fontFamily: 'ui-monospace, SFMono-Regular, Menlo, monospace', fontSize: 12 }}
            />
            <Paragraph type="secondary" style={{ marginTop: 8, marginBottom: 0 }}>
              保存前会校验 JSON 必须包含 articles 数组；清空编辑框并保存可移除该单元本类型内容。
            </Paragraph>
          </>
        )}
      </Modal>
    </div>
  );
}
