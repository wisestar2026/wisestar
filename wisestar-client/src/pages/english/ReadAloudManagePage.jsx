/**
 * ReadAloudManagePage.jsx - 英语课文跟读后台管理页
 *
 * URL: /english/read-aloud（权限复用 english:word:ai）
 *
 * 功能:
 *   1. 按版本/年级/册别/单元筛选已有课文跟读篇章
 *   2. 新增/编辑/删除篇章，逐句中英文可视化维护（保存为 [{en,zh}] JSON）
 *   3. 学员端 /student/english/read-aloud 读取同一张表
 *
 * 说明:
 *   静态种子 EnglishReadAloudSeeder 只在表为空时首次导入，之后完全由本页维护，
 *   后台删除或改名不会被重启覆盖。
 */

import { useCallback, useEffect, useState } from 'react';
import {
  Card, Button, Select, Space, Table, Input, InputNumber, Modal, Tag,
  Typography, message, Popconfirm, Empty, Divider,
} from 'antd';
import {
  PlusOutlined, EditOutlined, DeleteOutlined, ReloadOutlined,
} from '@ant-design/icons';
import {
  listReadAlouds, getReadAloudDetail, saveReadAloud, deleteReadAloud,
} from '../../api/readAloudAdmin';
import { listScenarioPackUnits } from '../../api/scenarioPack';
import {
  gradeOptionsOfVersion, versionOptionsOfGrade, gradeAfterVersion, versionAfterGrade,
} from '../../utils/englishOptions';

const TERMS = ['上册', '下册'];
const FALLBACK_UNITS = ['Unit 1', 'Unit 2', 'Unit 3', 'Unit 4', 'Unit 5', 'Unit 6', 'Unit 7', 'Unit 8'];
const { Text } = Typography;

const dataOf = (res) => res?.data;

function parseLines(content) {
  if (!content) return [];
  try {
    const arr = JSON.parse(content);
    if (!Array.isArray(arr)) return [];
    return arr.map((line) => ({ en: line?.en || '', zh: line?.zh || '' }));
  } catch {
    return [];
  }
}

const emptyForm = (base = {}) => ({
  id: undefined,
  version: base.version || '',
  grade: base.grade || '',
  term: base.term || '',
  unit: base.unit || '',
  title: '',
  source: '',
  sort: undefined,
  lines: [{ en: '', zh: '' }],
});

export default function ReadAloudManagePage() {
  const [version, setVersion] = useState('');
  const [grade, setGrade] = useState('');
  const [term, setTerm] = useState('');
  const [unit, setUnit] = useState('');
  const [keyword, setKeyword] = useState('');
  const [unitOptions, setUnitOptions] = useState(FALLBACK_UNITS);

  const [list, setList] = useState([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(10);
  const [loading, setLoading] = useState(false);

  const [open, setOpen] = useState(false);
  const [form, setForm] = useState(emptyForm());
  const [saving, setSaving] = useState(false);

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

  const loadList = useCallback(async () => {
    setLoading(true);
    try {
      const params = { current: page, pageSize };
      if (version) params.version = version;
      if (grade) params.grade = grade;
      if (term) params.term = term;
      if (unit) params.unit = unit;
      if (keyword.trim()) params.keyword = keyword.trim();
      const res = await listReadAlouds(params);
      const data = dataOf(res);
      setList(data?.list || []);
      setTotal(data?.total || 0);
    } catch {
      // 拦截器已统一提示
    } finally {
      setLoading(false);
    }
  }, [page, pageSize, version, grade, term, unit, keyword]);

  useEffect(() => {
    loadList();
  }, [loadList]);

  const resetFilters = () => {
    setVersion('');
    setGrade('');
    setTerm('');
    setUnit('');
    setKeyword('');
    setPage(1);
  };

  const openCreate = () => {
    setForm(emptyForm({ version, grade, term, unit }));
    setOpen(true);
  };

  const openEdit = async (row) => {
    try {
      const res = await getReadAloudDetail(row.id);
      const detail = dataOf(res);
      setForm({
        id: detail.id,
        version: detail.version || '',
        grade: detail.grade || '',
        term: detail.term || '',
        unit: detail.unit || '',
        title: detail.title || '',
        source: detail.source || '',
        sort: detail.sort ?? undefined,
        lines: parseLines(detail.content).length
          ? parseLines(detail.content)
          : [{ en: '', zh: '' }],
      });
      setOpen(true);
    } catch {
      // 拦截器已统一提示
    }
  };

  const updateLine = (index, key, value) => {
    setForm((prev) => {
      const lines = prev.lines.map((line, i) => (i === index ? { ...line, [key]: value } : line));
      return { ...prev, lines };
    });
  };

  const addLine = () => {
    setForm((prev) => ({ ...prev, lines: [...prev.lines, { en: '', zh: '' }] }));
  };

  const removeLine = (index) => {
    setForm((prev) => {
      const lines = prev.lines.filter((_, i) => i !== index);
      return { ...prev, lines: lines.length ? lines : [{ en: '', zh: '' }] };
    });
  };

  const handleSave = async () => {
    if (!form.version || !form.grade || !form.term || !form.unit) {
      message.warning('请选择教材版本、年级、册别与单元');
      return;
    }
    if (!form.title.trim()) {
      message.warning('请填写课文标题');
      return;
    }
    const lines = form.lines
      .map((line) => ({ en: (line.en || '').trim(), zh: (line.zh || '').trim() }))
      .filter((line) => line.en);
    if (!lines.length) {
      message.warning('至少需要一句英文');
      return;
    }
    setSaving(true);
    try {
      await saveReadAloud({
        id: form.id,
        version: form.version,
        grade: form.grade,
        term: form.term,
        unit: form.unit,
        title: form.title.trim(),
        source: form.source?.trim() || '',
        sort: form.sort ?? null,
        content: JSON.stringify(lines),
      });
      message.success(form.id ? '已保存修改' : '已新增课文');
      setOpen(false);
      loadList();
    } catch {
      // 拦截器已统一提示
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (id) => {
    try {
      await deleteReadAloud(id);
      message.success('已删除');
      loadList();
    } catch {
      // 拦截器已统一提示
    }
  };

  const columns = [
    { title: '版本', dataIndex: 'version', width: 80 },
    { title: '年级', dataIndex: 'grade', width: 70 },
    { title: '册别', dataIndex: 'term', width: 60 },
    { title: '单元', dataIndex: 'unit', width: 170, ellipsis: true },
    { title: '课文标题', dataIndex: 'title', ellipsis: true },
    { title: '来源', dataIndex: 'source', width: 120, ellipsis: true },
    { title: '排序', dataIndex: 'sort', width: 60 },
    {
      title: '句数',
      dataIndex: 'lineCount',
      width: 70,
      render: (v) => <Tag color="blue">{v ?? 0}</Tag>,
    },
    {
      title: '更新时间',
      dataIndex: 'createAt',
      width: 155,
      render: (v) => (v ? String(v).replace('T', ' ').slice(0, 19) : '-'),
    },
    {
      title: '操作',
      width: 150,
      fixed: 'right',
      render: (_, row) => (
        <Space>
          <Button size="small" icon={<EditOutlined />} onClick={() => openEdit(row)}>编辑</Button>
          <Popconfirm title="确认删除这篇课文？" onConfirm={() => handleDelete(row.id)}>
            <Button size="small" danger icon={<DeleteOutlined />}>删除</Button>
          </Popconfirm>
        </Space>
      ),
    },
  ];

  const validLineCount = form.lines.filter((line) => (line.en || '').trim()).length;

  return (
    <div style={{ maxWidth: 1400, margin: '0 auto', padding: 20 }}>
      <Card
        title="英语课文跟读管理"
        extra={<Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>新增课文</Button>}
      >
        <Space wrap style={{ marginBottom: 12 }}>
          <Select
            placeholder="教材版本"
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
            placeholder="年级"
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
            placeholder="册别"
            allowClear
            style={{ width: 90 }}
            value={term || undefined}
            onChange={(v) => { setTerm(v || ''); setPage(1); }}
            options={TERMS.map((v) => ({ value: v, label: v }))}
          />
          <Select
            placeholder="单元"
            allowClear
            style={{ width: 170 }}
            value={unit || undefined}
            onChange={(v) => { setUnit(v || ''); setPage(1); }}
            options={unitOptions.map((v) => ({ value: v, label: v }))}
          />
          <Input.Search
            placeholder="搜索课文标题"
            allowClear
            style={{ width: 200 }}
            value={keyword}
            onChange={(e) => setKeyword(e.target.value)}
            onSearch={() => setPage(1)}
          />
          <Button onClick={resetFilters}>重置</Button>
          <Button icon={<ReloadOutlined />} onClick={loadList}>刷新</Button>
        </Space>
        <Table
          rowKey="id"
          size="middle"
          loading={loading}
          columns={columns}
          dataSource={list}
          scroll={{ x: 1100 }}
          pagination={{
            current: page,
            pageSize,
            total,
            showSizeChanger: false,
            onChange: (cur, size) => {
              setPage(cur);
              setPageSize(size);
            },
          }}
        />
      </Card>

      <Modal
        title={form.id ? '编辑课文跟读' : '新增课文跟读'}
        open={open}
        onCancel={() => setOpen(false)}
        onOk={handleSave}
        okText="保存"
        confirmLoading={saving}
        width={900}
        destroyOnClose
      >
        <Space wrap style={{ marginBottom: 12 }}>
          <Select
            placeholder="版本"
            style={{ width: 120 }}
            value={form.version || undefined}
            onChange={(v) => {
              setForm((prev) => ({
                ...prev,
                version: v,
                grade: gradeAfterVersion(v, prev.grade),
              }));
            }}
            options={versionOptionsOfGrade(form.grade)}
          />
          <Select
            placeholder="年级"
            style={{ width: 110 }}
            value={form.grade || undefined}
            onChange={(v) => {
              setForm((prev) => ({
                ...prev,
                grade: v,
                version: versionAfterGrade(prev.version, v),
              }));
            }}
            options={gradeOptionsOfVersion(form.version)}
          />
          <Select
            placeholder="册别"
            style={{ width: 90 }}
            value={form.term || undefined}
            onChange={(v) => setForm((prev) => ({ ...prev, term: v }))}
            options={TERMS.map((v) => ({ value: v, label: v }))}
          />
          <Select
            placeholder="单元"
            style={{ width: 160 }}
            value={form.unit || undefined}
            onChange={(v) => setForm((prev) => ({ ...prev, unit: v }))}
            options={unitOptions.map((v) => ({ value: v, label: v }))}
          />
          <InputNumber
            placeholder="排序"
            min={0}
            style={{ width: 90 }}
            value={form.sort}
            onChange={(v) => setForm((prev) => ({ ...prev, sort: v ?? undefined }))}
          />
        </Space>
        <Space wrap style={{ display: 'flex', marginBottom: 12 }}>
          <Input
            placeholder="课文标题 / 板块名"
            style={{ width: 360 }}
            value={form.title}
            onChange={(e) => setForm((prev) => ({ ...prev, title: e.target.value }))}
          />
          <Input
            placeholder="来源说明（可选）"
            style={{ width: 300 }}
            value={form.source}
            onChange={(e) => setForm((prev) => ({ ...prev, source: e.target.value }))}
          />
        </Space>

        <Divider orientation="left" style={{ margin: '8px 0' }}>
          逐句内容 <Text type="secondary">（共 {validLineCount} 句）</Text>
        </Divider>

        {form.lines.length === 0 && <Empty description="暂无句子" />}
        <div style={{ display: 'flex', gap: 8, marginBottom: 6 }}>
          <Text type="secondary" style={{ flex: 2 }}>英文原文</Text>
          <Text type="secondary" style={{ flex: 1 }}>中文翻译</Text>
          <span style={{ width: 32 }} />
        </div>
        {form.lines.map((line, index) => (
          <div key={index} style={{ display: 'flex', gap: 8, marginBottom: 8 }}>
            <Input
              style={{ flex: 2 }}
              placeholder={`第 ${index + 1} 句英文`}
              value={line.en}
              onChange={(e) => updateLine(index, 'en', e.target.value)}
            />
            <Input
              style={{ flex: 1 }}
              placeholder="中文翻译（可选）"
              value={line.zh}
              onChange={(e) => updateLine(index, 'zh', e.target.value)}
            />
            <Button danger icon={<DeleteOutlined />} onClick={() => removeLine(index)} />
          </div>
        ))}
        <Button type="dashed" block icon={<PlusOutlined />} onClick={addLine}>添加一句</Button>
      </Modal>
    </div>
  );
}
