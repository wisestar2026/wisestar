import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate, useParams, useSearchParams } from 'react-router-dom'
import {
  App as AntApp,
  Button,
  Card,
  Empty,
  Form,
  Input,
  InputNumber,
  Modal,
  Radio,
  Select,
  Space,
  Table,
  Tag,
  Typography,
} from 'antd'
import {
  ArrowDownOutlined,
  ArrowLeftOutlined,
  ArrowUpOutlined,
  DeleteOutlined,
  EditOutlined,
  PlusOutlined,
  PrinterOutlined,
  SaveOutlined,
  SnippetsOutlined,
} from '@ant-design/icons'
import {
  DIFFICULTY_OPTIONS,
  GRADES,
  PAPER_VIEWS,
  QUESTION_TYPES,
  SEMESTERS,
  SUBJECTS,
} from '../constants'
import {
  createPaper,
  fetchPaper,
  fetchQuestionBank,
  fetchRemoteBank,
  savePaperTemplate,
  updatePaper,
} from '../api/paper'

const { Text, Title } = Typography

const emptySnapshot = () => ({
  type: '单项选择',
  difficulty: '中等',
  stem: '',
  answer: '',
  analysis: '',
  kpRefs: [],
  sourceLabel: '临时题',
})

const newItemKey = () =>
  globalThis.crypto?.randomUUID?.() || `tmp-${Date.now()}-${Math.random().toString(16).slice(2)}`

export default function PaperEditPage() {
  const { id } = useParams()
  const isNew = !id
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const { message } = AntApp.useApp()

  const [paperForm] = Form.useForm()
  const [itemForm] = Form.useForm()
  const [templateForm] = Form.useForm()

  const [paper, setPaper] = useState(null)
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(false)
  const [saving, setSaving] = useState(false)

  const [itemOpen, setItemOpen] = useState(false)
  const [editingIndex, setEditingIndex] = useState(-1)

  const [bankOpen, setBankOpen] = useState(false)
  const [bankRows, setBankRows] = useState([])
  const [bankTotal, setBankTotal] = useState(0)
  const [bankLoading, setBankLoading] = useState(false)
  const [bankQuery, setBankQuery] = useState({ current: 1, pageSize: 10, source: 'EXAM', mode: 'kp', kp: '' })
  const [bankFilters, setBankFilters] = useState({})
  const [selectedKeys, setSelectedKeys] = useState([])
  const [selectedMap, setSelectedMap] = useState({})

  const [previewOpen, setPreviewOpen] = useState(false)
  const [previewView, setPreviewView] = useState('STUDENT')

  const [templateOpen, setTemplateOpen] = useState(false)

  const totalScore = useMemo(
    () => items.reduce((sum, item) => sum + Number(item.score || 0), 0),
    [items],
  )

  const load = useCallback(async () => {
    if (isNew) {
      paperForm.setFieldsValue({
        name: searchParams.get('name') || '',
        grade: searchParams.get('grade') || undefined,
        subject: searchParams.get('subject') || undefined,
        semester: searchParams.get('semester') || undefined,
        duration: 90,
      })
      setPaper(null)
      setItems([])
      return
    }
    setLoading(true)
    try {
      const detail = await fetchPaper(id)
      setPaper(detail.paper)
      setItems((detail.items || []).map((item) => ({ ...item, _key: item.id })))
      paperForm.setFieldsValue(detail.paper)
    } catch (e) {
      message.error(e.message)
    } finally {
      setLoading(false)
    }
  }, [id, isNew, paperForm, searchParams, message])

  useEffect(() => {
    load()
  }, [load])

  useEffect(() => {
    if (!bankOpen) return
    let active = true
    setBankLoading(true)
    const values = paperForm.getFieldsValue()
    const defaultGrade = values.grade || paper?.grade || undefined
    const remote = bankQuery.source === 'REMOTE'
    const params = {
      current: bankQuery.current,
      pageSize: bankQuery.pageSize,
      subject: values.subject || paper?.subject || undefined,
      grade:
        bankQuery.mode === 'filter'
          ? 'grade' in bankFilters
            ? bankFilters.grade || undefined
            : defaultGrade
          : defaultGrade,
      ...(bankQuery.mode === 'kp'
        ? { kp: bankQuery.kp || undefined }
        : {
            type: bankFilters.type || undefined,
            difficulty: bankFilters.difficulty || undefined,
            keyword: bankFilters.keyword || undefined,
          }),
    }
    const request = remote ? fetchRemoteBank(params) : fetchQuestionBank(params)
    request
      .then((data) => {
        if (!active) return
        setBankRows(data.list)
        setBankTotal(data.total)
      })
      .catch((e) => {
        if (active) message.error(e.message)
      })
      .finally(() => {
        if (active) setBankLoading(false)
      })
    return () => {
      active = false
    }
  }, [bankOpen, bankQuery, bankFilters, paper, paperForm, message])

  const openBank = () => {
    const source = searchParams.get('source') === 'REMOTE' ? 'REMOTE' : 'EXAM'
    setBankQuery({ current: 1, pageSize: 10, source, mode: 'kp', kp: searchParams.get('kp') || '' })
    setBankFilters({})
    setSelectedKeys([])
    setSelectedMap({})
    setBankOpen(true)
  }

  const addQuestions = (questions) => {
    if (!questions.length) {
      message.warning('请先选择题目')
      return
    }
    let added = 0
    setItems((prev) => {
      const existing = new Set(prev.map((item) => item.sourceId).filter(Boolean))
      const additions = questions
        .filter((q) => !existing.has(q.questionId))
        .map((q) => {
          added += 1
          const remote = q.sourceType === 'REMOTE'
          return {
            _key: q.questionId,
            sourceType: q.sourceType || 'EXAM',
            sourceId: q.questionId,
            score: Number(q.score || 5),
            snapshot: {
              type: q.type,
              difficulty: q.difficulty,
              stem: q.stem,
              answer: q.answer,
              analysis: q.analysis,
              kpRefs: q.kpRefs || [],
              sourceLabel: remote
                ? `远端·${q.examPaperName || '题库'}`
                : `真题·${q.examPaperName || ''} 第${q.no}题`,
            },
          }
        })
      return [...prev, ...additions]
    })
    if (added < questions.length) message.info('已跳过重复题目')
    message.success(`已加入 ${added} 题`)
    setBankOpen(false)
  }

  const addSelected = () => {
    addQuestions(selectedKeys.map((key) => selectedMap[key]).filter(Boolean))
  }

  const openTemp = () => {
    setEditingIndex(-1)
    itemForm.resetFields()
    itemForm.setFieldsValue({ ...emptySnapshot(), score: 5 })
    setItemOpen(true)
  }

  const openEditItem = (record, index) => {
    setEditingIndex(index)
    itemForm.setFieldsValue({ ...(record.snapshot || emptySnapshot()), score: Number(record.score || 0) })
    setItemOpen(true)
  }

  const saveItem = async () => {
    try {
      const values = await itemForm.validateFields()
      const { score, ...snapshot } = values
      const base = editingIndex >= 0 ? items[editingIndex] : null
      const next = {
        _key: base?._key || newItemKey(),
        sourceType: base?.sourceType || 'TEMP',
        sourceId: base?.sourceId || null,
        score: Number(score || 0),
        snapshot: {
          ...snapshot,
          kpRefs: snapshot.kpRefs || [],
          sourceLabel: base?.snapshot?.sourceLabel || snapshot.sourceLabel || '临时题',
        },
      }
      if (editingIndex >= 0) {
        setItems((prev) => prev.map((item, index) => (index === editingIndex ? { ...item, ...next } : item)))
      } else {
        setItems((prev) => [...prev, next])
      }
      setItemOpen(false)
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    }
  }

  const moveItem = (index, delta) => {
    const target = index + delta
    if (target < 0 || target >= items.length) return
    setItems((prev) => {
      const next = [...prev]
      const temp = next[index]
      next[index] = next[target]
      next[target] = temp
      return next
    })
  }

  const removeItem = (index) => {
    setItems((prev) => prev.filter((_, i) => i !== index))
  }

  const changeScore = (index, value) => {
    setItems((prev) => prev.map((item, i) => (i === index ? { ...item, score: Number(value || 0) } : item)))
  }

  const payload = (values) => ({
    ...values,
    viewType: 'STUDENT',
    items: items.map((item) => ({
      sourceType: item.sourceType,
      sourceId: item.sourceId,
      score: Number(item.score || 0),
      snapshot: item.snapshot,
    })),
  })

  const save = async () => {
    try {
      const values = await paperForm.validateFields()
      setSaving(true)
      if (isNew) {
        const detail = await createPaper(payload(values))
        message.success('试卷已保存')
        navigate(`/papers/${detail.paper.id}`, { replace: true })
      } else {
        const detail = await updatePaper(id, payload(values))
        setPaper(detail.paper)
        setItems((detail.items || []).map((item) => ({ ...item, _key: item.id })))
        message.success('试卷已保存')
      }
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const openTemplate = () => {
    const values = paperForm.getFieldsValue()
    templateForm.setFieldsValue({ templateName: `${values.name || '未命名试卷'} 模板` })
    setTemplateOpen(true)
  }

  const saveTemplate = async () => {
    if (isNew) {
      message.warning('请先保存试卷再存为模板')
      return
    }
    try {
      const values = await templateForm.validateFields()
      await savePaperTemplate(id, values.templateName)
      message.success('已保存为模板')
      setTemplateOpen(false)
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    }
  }

  const openPreview = (view) => {
    setPreviewView(view)
    setPreviewOpen(true)
  }

  if (loading) {
    return <Card loading />
  }

  const formValues = paperForm.getFieldsValue()
  const previewPaper = {
    ...paper,
    ...formValues,
    totalScore,
  }
  const previewItems =
    previewView === 'STUDENT'
      ? items.map((item) => ({
          ...item,
          snapshot: item.snapshot ? { ...item.snapshot, answer: null, analysis: null } : null,
        }))
      : items

  const columns = [
    {
      title: '序号',
      key: 'sort',
      width: 90,
      render: (_, __, index) => (
        <Space size={2}>
          <Button
            size="small"
            type="text"
            icon={<ArrowUpOutlined />}
            disabled={index === 0}
            onClick={() => moveItem(index, -1)}
          />
          <span>{index + 1}</span>
          <Button
            size="small"
            type="text"
            icon={<ArrowDownOutlined />}
            disabled={index === items.length - 1}
            onClick={() => moveItem(index, 1)}
          />
        </Space>
      ),
    },
    {
      title: '题型',
      key: 'type',
      width: 110,
      render: (_, record) => record.snapshot?.type || '-',
    },
    {
      title: '题干',
      key: 'stem',
      ellipsis: true,
      render: (_, record) => record.snapshot?.stem || '（空题干）',
    },
    {
      title: '分值',
      key: 'score',
      width: 100,
      render: (_, record, index) => (
        <InputNumber
          min={0}
          step={0.5}
          value={Number(record.score || 0)}
          style={{ width: 80 }}
          onChange={(value) => changeScore(index, value)}
        />
      ),
    },
    {
      title: '来源',
      key: 'source',
      width: 200,
      ellipsis: true,
      render: (_, record) => (
        <Tag color={record.sourceType === 'EXAM' ? 'blue' : record.sourceType === 'REMOTE' ? 'green' : 'default'}>
          {record.snapshot?.sourceLabel || record.sourceType}
        </Tag>
      ),
    },
    {
      title: '操作',
      key: 'actions',
      width: 140,
      render: (_, record, index) => (
        <Space size={4}>
          <Button size="small" type="link" icon={<EditOutlined />} onClick={() => openEditItem(record, index)}>
            编辑
          </Button>
          <Button size="small" type="link" danger icon={<DeleteOutlined />} onClick={() => removeItem(index)}>
            移除
          </Button>
        </Space>
      ),
    },
  ]

  const bankColumns = [
    { title: '来源', dataIndex: 'examPaperName', width: 180, ellipsis: true },
    { title: '题号', dataIndex: 'no', width: 70 },
    { title: '题型', dataIndex: 'type', width: 90 },
    { title: '难度', dataIndex: 'difficulty', width: 70 },
    { title: '分值', dataIndex: 'score', width: 60 },
    { title: '题干', dataIndex: 'stem', ellipsis: true },
    {
      title: '',
      key: 'add',
      width: 90,
      render: (_, record) => (
        <Button size="small" type="link" onClick={() => addQuestions([record])}>
          加入
        </Button>
      ),
    },
  ]

  return (
    <Card loading={loading}>
      <Space orientation="vertical" size={16} style={{ width: '100%' }}>
        <Space align="center" style={{ width: '100%', justifyContent: 'space-between' }}>
          <Space align="center">
            <Button icon={<ArrowLeftOutlined />} onClick={() => navigate('/papers')}>
              返回
            </Button>
            <Title level={4} style={{ margin: 0 }}>
              {isNew ? '新建试卷' : paper?.name || '组卷工作台'}
            </Title>
            {paper?.template && <Tag color="purple">模板</Tag>}
          </Space>
          <Space wrap>
            <Button icon={<SnippetsOutlined />} onClick={openBank}>
              从题库选题
            </Button>
            <Button icon={<PlusOutlined />} onClick={openTemp}>
              手动补题
            </Button>
            <Button icon={<PrinterOutlined />} onClick={() => openPreview('STUDENT')}>
              预览 / 打印
            </Button>
            <Button icon={<SaveOutlined />} onClick={openTemplate} disabled={isNew}>
              存为模板
            </Button>
            <Button type="primary" loading={saving} onClick={save}>
              保存试卷
            </Button>
          </Space>
        </Space>

        <Form form={paperForm} layout="vertical" requiredMark={false}>
          <Space size={16} wrap style={{ width: '100%' }}>
            <Form.Item
              name="name"
              label="试卷名称"
              rules={[{ required: true, message: '请输入试卷名称' }]}
              style={{ minWidth: 320 }}
            >
              <Input placeholder="如：七年级上学期数学期末模拟卷" />
            </Form.Item>
            <Form.Item name="grade" label="年级">
              <Select allowClear style={{ width: 120 }} options={GRADES.map((g) => ({ value: g, label: g }))} />
            </Form.Item>
            <Form.Item name="subject" label="学科">
              <Select allowClear style={{ width: 120 }} options={SUBJECTS.map((s) => ({ value: s, label: s }))} />
            </Form.Item>
            <Form.Item name="semester" label="学期">
              <Select allowClear style={{ width: 200 }} options={SEMESTERS} />
            </Form.Item>
            <Form.Item name="duration" label="时长（分钟）">
              <InputNumber min={0} style={{ width: 110 }} />
            </Form.Item>
            <Form.Item name="author" label="命题人">
              <Input style={{ width: 140 }} />
            </Form.Item>
            <Form.Item label="总分">
              <Input value={totalScore} readOnly style={{ width: 90 }} />
            </Form.Item>
          </Space>
          <Form.Item name="remark" label="备注">
            <Input.TextArea rows={2} placeholder="试卷用途、范围等说明" />
          </Form.Item>
        </Form>

        <Table
          rowKey="_key"
          size="middle"
          columns={columns}
          dataSource={items}
          pagination={false}
          locale={{ emptyText: <Empty description="还没有题目，从题库选题或手动补题" /> }}
          footer={() => (
            <Text strong>
              共 {items.length} 题，合计 {totalScore} 分
            </Text>
          )}
        />
      </Space>

      <Modal
        open={bankOpen}
        title="从题库选题"
        width={1000}
        okText={`加入已选（${selectedKeys.length}）`}
        cancelText="取消"
        onCancel={() => setBankOpen(false)}
        onOk={addSelected}
      >
        <Space orientation="vertical" size={12} style={{ width: '100%' }}>
          <Radio.Group
            value={bankQuery.source}
            onChange={(e) =>
              setBankQuery({
                current: 1,
                pageSize: 10,
                source: e.target.value,
                mode: 'kp',
                kp: '',
              })
            }
            optionType="button"
          >
            <Radio.Button value="EXAM">真题库</Radio.Button>
            <Radio.Button value="REMOTE">远端题库</Radio.Button>
          </Radio.Group>
          <Radio.Group
            value={bankQuery.mode}
            onChange={(e) =>
              setBankQuery((prev) => ({ ...prev, current: 1, mode: e.target.value, kp: '' }))
            }
            optionType="button"
          >
            <Radio.Button value="kp">按知识点筛选</Radio.Button>
            <Radio.Button value="filter">按题型/难度检索</Radio.Button>
          </Radio.Group>
          {bankQuery.mode === 'kp' ? (
            <Space wrap>
              <Input.Search
                allowClear
                placeholder="输入知识点名称"
                style={{ width: 260 }}
                onSearch={(value) => setBankQuery((prev) => ({ ...prev, current: 1, kp: value }))}
              />
              <Text type="secondary">已按当前试卷的年级与学科过滤</Text>
            </Space>
          ) : (
            <Space wrap>
              <Select
                allowClear
                placeholder="年级"
                style={{ width: 110 }}
                options={GRADES.map((g) => ({ value: g, label: g }))}
                onChange={(value) => {
                  setBankFilters((prev) => ({ ...prev, grade: value }))
                  setBankQuery((prev) => ({ ...prev, current: 1 }))
                }}
              />
              <Select
                allowClear
                placeholder="题型"
                style={{ width: 130 }}
                options={QUESTION_TYPES.map((t) => ({ value: t, label: t }))}
                onChange={(value) => {
                  setBankFilters((prev) => ({ ...prev, type: value }))
                  setBankQuery((prev) => ({ ...prev, current: 1 }))
                }}
              />
              <Select
                allowClear
                placeholder="难度"
                style={{ width: 110 }}
                options={DIFFICULTY_OPTIONS}
                onChange={(value) => {
                  setBankFilters((prev) => ({ ...prev, difficulty: value }))
                  setBankQuery((prev) => ({ ...prev, current: 1 }))
                }}
              />
              <Input.Search
                allowClear
                placeholder="题干关键词"
                style={{ width: 220 }}
                onSearch={(value) => {
                  setBankFilters((prev) => ({ ...prev, keyword: value }))
                  setBankQuery((prev) => ({ ...prev, current: 1 }))
                }}
              />
            </Space>
          )}
          <Table
            size="small"
            rowKey="questionId"
            loading={bankLoading}
            columns={bankColumns}
            dataSource={bankRows}
            rowSelection={{
              selectedRowKeys: selectedKeys,
              onChange: (keys, rows) => {
                setSelectedKeys(keys)
                setSelectedMap(Object.fromEntries(rows.map((row) => [row.questionId, row])))
              },
            }}
            pagination={{
              current: bankQuery.current,
              pageSize: bankQuery.pageSize,
              total: bankTotal,
              showSizeChanger: false,
              onChange: (page, size) => {
                setSelectedKeys([])
                setSelectedMap({})
                setBankQuery((prev) => ({ ...prev, current: page, pageSize: size }))
              },
            }}
          />
        </Space>
      </Modal>

      <Modal
        open={itemOpen}
        title={editingIndex >= 0 ? '编辑题目' : '手动补题'}
        width={720}
        okText="保存"
        cancelText="取消"
        onCancel={() => setItemOpen(false)}
        onOk={saveItem}
      >
        <Form form={itemForm} layout="vertical">
          <Space size={12} style={{ width: '100%' }}>
            <Form.Item name="type" label="题型" style={{ width: 150 }}>
              <Select options={QUESTION_TYPES.map((t) => ({ value: t, label: t }))} />
            </Form.Item>
            <Form.Item name="difficulty" label="难度" style={{ width: 120 }}>
              <Select options={DIFFICULTY_OPTIONS} />
            </Form.Item>
            <Form.Item name="score" label="分值" style={{ width: 110 }}>
              <InputNumber min={0} step={0.5} style={{ width: '100%' }} />
            </Form.Item>
          </Space>
          <Form.Item name="stem" label="题干" rules={[{ required: true, message: '请输入题干' }]}>
            <Input.TextArea rows={4} />
          </Form.Item>
          <Form.Item name="answer" label="答案">
            <Input.TextArea rows={2} />
          </Form.Item>
          <Form.Item name="analysis" label="解析">
            <Input.TextArea rows={2} />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        open={previewOpen}
        title={null}
        width={860}
        footer={[
          <Radio.Group
            key="view"
            value={previewView}
            onChange={(e) => setPreviewView(e.target.value)}
            optionType="button"
            options={PAPER_VIEWS}
          />,
          <Button key="print" type="primary" icon={<PrinterOutlined />} onClick={() => window.print()}>
            打印 / 导出 PDF
          </Button>,
        ]}
        onCancel={() => setPreviewOpen(false)}
      >
        <div className="paper-print-area">
          <h1 className="paper-print-title">{previewPaper.name || '未命名试卷'}</h1>
          <div className="paper-print-meta">
            {[previewPaper.grade, previewPaper.subject, `${totalScore} 分`]
              .filter(Boolean)
              .join(' · ')}
            {previewPaper.duration ? ` · ${previewPaper.duration} 分钟` : ''}
            {` · ${previewView === 'TEACHER' ? '教师卷' : '学生卷'}`}
          </div>
          {previewItems.length === 0 && <Empty description="暂无题目" />}
          {previewItems.map((item, index) => (
            <div className="paper-print-q" key={index}>
              <div className="paper-print-stem">
                <span className="paper-print-no">{index + 1}.</span>
                {item.snapshot?.type && <Tag>{item.snapshot.type}</Tag>}
                <span className="paper-print-score">{Number(item.score || 0)} 分</span>
                <span style={{ whiteSpace: 'pre-wrap' }}>{item.snapshot?.stem}</span>
              </div>
              {previewView === 'TEACHER' && item.snapshot?.answer && (
                <div className="paper-print-answer">答案：{item.snapshot.answer}</div>
              )}
              {previewView === 'TEACHER' && item.snapshot?.analysis && (
                <div className="paper-print-analysis">解析：{item.snapshot.analysis}</div>
              )}
            </div>
          ))}
        </div>
      </Modal>

      <Modal
        open={templateOpen}
        title="保存为模板"
        okText="保存"
        cancelText="取消"
        onCancel={() => setTemplateOpen(false)}
        onOk={saveTemplate}
      >
        <Form form={templateForm} layout="vertical">
          <Form.Item
            name="templateName"
            label="模板名称"
            rules={[{ required: true, message: '请输入模板名称' }]}
          >
            <Input placeholder="如：七年级数学期末标准卷" />
          </Form.Item>
        </Form>
      </Modal>
    </Card>
  )
}
