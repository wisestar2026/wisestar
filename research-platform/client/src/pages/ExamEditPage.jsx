import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import {
  Alert,
  App as AntApp,
  Button,
  Card,
  Descriptions,
  Form,
  Input,
  InputNumber,
  Modal,
  Radio,
  Select,
  Space,
  Switch,
  Table,
  Tag,
  Typography,
} from 'antd'
import {
  ArrowLeftOutlined,
  DeleteOutlined,
  EditOutlined,
  PlusOutlined,
} from '@ant-design/icons'
import {
  DIFFICULTY_OPTIONS,
  EXAM_TYPES,
  GRADES,
  QUESTION_TYPES,
  SEMESTERS,
  SUBJECTS,
  examStatusMeta,
} from '../constants'
import {
  addExamQuestion,
  deleteExamQuestion,
  fetchExam,
  reviewExam,
  submitExam,
  updateExam,
  updateExamQuestion,
} from '../api/exam'
import { fetchGraphSubjects, fetchKnowledgeGraph } from '../api/graph'
import { useAuthStore } from '../store/auth'

const { Text, Title } = Typography

export default function ExamEditPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const { message, modal } = AntApp.useApp()
  const user = useAuthStore((s) => s.user)
  const canReview = user?.role === 'ADMIN' || user?.role === 'SUPERVISOR'

  const [paperForm] = Form.useForm()
  const [qForm] = Form.useForm()
  const [reviewForm] = Form.useForm()

  const [paper, setPaper] = useState(null)
  const [questions, setQuestions] = useState([])
  const [loading, setLoading] = useState(false)
  const [saving, setSaving] = useState(false)

  const [paperOpen, setPaperOpen] = useState(false)
  const [qOpen, setQOpen] = useState(false)
  const [editingQ, setEditingQ] = useState(null)
  const [reviewOpen, setReviewOpen] = useState(false)

  const [nodes, setNodes] = useState([])
  const [refNames, setRefNames] = useState({})

  const editable = paper?.status === 'DRAFT'

  const load = useCallback(async () => {
    setLoading(true)
    try {
      const detail = await fetchExam(id)
      setPaper(detail.paper)
      setQuestions(detail.questions)
      const nameMap = {}
      detail.questions.forEach((q) => {
        ;(q.kpRefs || []).forEach((ref) => {
          if (ref.id) nameMap[ref.id] = ref.name
        })
      })
      setRefNames(nameMap)
      paperForm.setFieldsValue(detail.paper)
    } catch (e) {
      message.error(e.message)
    } finally {
      setLoading(false)
    }
  }, [id, paperForm, message])

  useEffect(() => {
    load()
  }, [load])

  useEffect(() => {
    if (!paper?.subject) return
    let active = true
    ;(async () => {
      try {
        const subjects = await fetchGraphSubjects()
        const match = (subjects || []).find((s) => s.name === paper.subject)
        if (!match) return
        const graph = await fetchKnowledgeGraph({ subjectId: match.id, grade: paper.grade || undefined })
        if (active) setNodes(graph?.nodes || [])
      } catch {
        if (active) setNodes([])
      }
    })()
    return () => {
      active = false
    }
  }, [paper?.subject, paper?.grade])

  const nodeMap = useMemo(() => new Map(nodes.map((n) => [n.id, n])), [nodes])
  const kpOptions = useMemo(
    () =>
      nodes.map((n) => ({
        value: n.id,
        label: `${n.name}${n.sectionName ? ` · ${n.sectionName}` : ''}`,
      })),
    [nodes],
  )

  const totalScore = useMemo(
    () => questions.reduce((sum, q) => sum + Number(q.score || 0), 0),
    [questions],
  )

  const savePaper = async () => {
    try {
      const values = await paperForm.validateFields()
      setSaving(true)
      await updateExam(id, values)
      message.success('试卷信息已保存')
      setPaperOpen(false)
      load()
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const openAddQ = () => {
    setEditingQ(null)
    qForm.resetFields()
    qForm.setFieldsValue({ type: '单项选择', score: 5, difficulty: '中等', key: false, kpRefs: [] })
    setQOpen(true)
  }

  const openEditQ = (record) => {
    setEditingQ(record)
    qForm.setFieldsValue({
      ...record,
      kpRefs: (record.kpRefs || []).map((r) => r.id),
    })
    setQOpen(true)
  }

  const saveQ = async () => {
    try {
      const values = await qForm.validateFields()
      const kpRefs = (values.kpRefs || []).map((kid) => ({
        id: kid,
        name: nodeMap.get(kid)?.name || refNames[kid] || kid,
      }))
      const payload = { ...values, kpRefs }
      setSaving(true)
      if (editingQ) {
        await updateExamQuestion(editingQ.id, payload)
      } else {
        await addExamQuestion(id, payload)
      }
      message.success('题目已保存')
      setQOpen(false)
      load()
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const removeQ = (record) => {
    modal.confirm({
      title: '删除题目',
      content: `确认删除第 ${record.no} 题？`,
      okText: '删除',
      okButtonProps: { danger: true },
      cancelText: '取消',
      onOk: async () => {
        try {
          await deleteExamQuestion(record.id)
          message.success('已删除')
          load()
        } catch (e) {
          message.error(e.message)
          throw e
        }
      },
    })
  }

  const doSubmit = () => {
    modal.confirm({
      title: '提交审核',
      content: '提交后不可直接修改题目，确认提交？',
      okText: '提交',
      cancelText: '取消',
      onOk: async () => {
        try {
          await submitExam(id)
          message.success('已提交审核')
          load()
        } catch (e) {
          message.error(e.message)
          throw e
        }
      },
    })
  }

  const openReview = () => {
    reviewForm.resetFields()
    reviewForm.setFieldsValue({ approve: true, remark: '' })
    setReviewOpen(true)
  }

  const submitReview = async () => {
    try {
      const values = await reviewForm.validateFields()
      setSaving(true)
      await reviewExam(id, values)
      message.success(values.approve ? '已归档' : '已驳回')
      setReviewOpen(false)
      load()
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const columns = useMemo(
    () => [
      { title: '题号', dataIndex: 'no', width: 80 },
      { title: '题型', dataIndex: 'type', width: 110 },
      {
        title: '分值',
        dataIndex: 'score',
        width: 80,
        render: (value) => `${Number(value || 0)} 分`,
      },
      {
        title: '难度',
        dataIndex: 'difficulty',
        width: 80,
        render: (value) => value || '-',
      },
      {
        title: '重点',
        dataIndex: 'key',
        width: 70,
        render: (value) => (value ? <Tag color="red">重点</Tag> : '-'),
      },
      {
        title: '知识点',
        dataIndex: 'kpRefs',
        width: 200,
        render: (refs) =>
          refs && refs.length ? (
            <Space size={4} wrap>
              {refs.map((r) => (
                <Tag key={r.id}>{r.name}</Tag>
              ))}
            </Space>
          ) : (
            <Text type="secondary">未关联</Text>
          ),
      },
      {
        title: '题干',
        dataIndex: 'stem',
        ellipsis: true,
        render: (value) => value || <Text type="secondary">未填写</Text>,
      },
      {
        title: '操作',
        width: 150,
        render: (_, record) =>
          editable ? (
            <Space size={4}>
              <Button size="small" icon={<EditOutlined />} onClick={() => openEditQ(record)} />
              <Button size="small" danger icon={<DeleteOutlined />} onClick={() => removeQ(record)} />
            </Space>
          ) : (
            <Text type="secondary">只读</Text>
          ),
      },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [editable, nodeMap, refNames],
  )

  if (!paper) {
    return (
      <Card variant="borderless" loading={loading}>
        <Text type="secondary">加载中…</Text>
      </Card>
    )
  }

  const meta = examStatusMeta(paper.status)

  return (
    <Space orientation="vertical" size={16} style={{ width: '100%' }}>
      <Card variant="borderless">
        <div className="plan-toolbar">
          <Button icon={<ArrowLeftOutlined />} onClick={() => navigate('/exams')}>返回真题列表</Button>
          <Title level={5} style={{ margin: 0 }}>{paper.name}</Title>
          <Tag color={meta.color}>{meta.label}</Tag>
          <span className="spacer" />
          {editable && <Button onClick={() => { paperForm.setFieldsValue(paper); setPaperOpen(true) }}>编辑试卷信息</Button>}
          {editable && <Button type="primary" onClick={doSubmit}>提交审核</Button>}
          {paper.status === 'PENDING' && canReview && <Button type="primary" onClick={openReview}>审核</Button>}
        </div>
        {paper.rejectReason && (
          <Alert style={{ marginTop: 8 }} type="warning" showIcon message="驳回意见" description={paper.rejectReason} />
        )}
        <Descriptions column={4} size="small" style={{ marginTop: 12 }}>
          <Descriptions.Item label="学期">{SEMESTERS.find((s) => s.value === paper.semester)?.label || paper.semester || '-'}</Descriptions.Item>
          <Descriptions.Item label="年级">{paper.grade || '-'}</Descriptions.Item>
          <Descriptions.Item label="学科">{paper.subject || '-'}</Descriptions.Item>
          <Descriptions.Item label="类型">{paper.examType || '-'}</Descriptions.Item>
          <Descriptions.Item label="地区">{paper.district || '-'}</Descriptions.Item>
          <Descriptions.Item label="学校">{paper.school || '-'}</Descriptions.Item>
          <Descriptions.Item label="题量">{questions.length} 题</Descriptions.Item>
          <Descriptions.Item label="分值">{totalScore} / {Number(paper.totalScore || 0)} 分</Descriptions.Item>
        </Descriptions>
      </Card>

      <Card
        variant="borderless"
        title={`逐题录入（${questions.length} 题）`}
        extra={editable ? <Button type="primary" icon={<PlusOutlined />} onClick={openAddQ}>新增题目</Button> : null}
      >
        <Table
          rowKey="id"
          size="middle"
          loading={loading}
          dataSource={questions}
          columns={columns}
          pagination={false}
          locale={{ emptyText: '还没有题目，点击「新增题目」逐题录入' }}
        />
      </Card>

      <Modal
        title="编辑试卷信息"
        open={paperOpen}
        onCancel={() => setPaperOpen(false)}
        onOk={savePaper}
        confirmLoading={saving}
        okText="保存"
        width={720}
        destroyOnHidden
      >
        <Form form={paperForm} layout="vertical">
          <Form.Item name="name" label="试卷名称" rules={[{ required: true, message: '请填写试卷名称' }]}>
            <Input maxLength={200} />
          </Form.Item>
          <Space wrap>
            <Form.Item name="semester" label="学期" style={{ width: 260 }}>
              <Select options={SEMESTERS} />
            </Form.Item>
            <Form.Item name="grade" label="年级" style={{ width: 120 }}>
              <Select options={GRADES.map((g) => ({ value: g, label: g }))} />
            </Form.Item>
            <Form.Item name="subject" label="学科" style={{ width: 110 }}>
              <Select options={SUBJECTS.map((s) => ({ value: s, label: s }))} />
            </Form.Item>
            <Form.Item name="examType" label="试卷类型" style={{ width: 120 }}>
              <Select options={EXAM_TYPES.map((t) => ({ value: t, label: t }))} />
            </Form.Item>
          </Space>
          <Space wrap>
            <Form.Item name="district" label="地区" style={{ width: 180 }}>
              <Input maxLength={100} />
            </Form.Item>
            <Form.Item name="school" label="学校" style={{ width: 220 }}>
              <Input maxLength={100} />
            </Form.Item>
            <Form.Item name="totalScore" label="总分" style={{ width: 120 }}>
              <InputNumber min={0} max={1000} style={{ width: '100%' }} addonAfter="分" />
            </Form.Item>
          </Space>
          <Form.Item name="pdfUrl" label="原卷附件链接">
            <Input maxLength={500} />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title={editingQ ? `编辑第 ${editingQ.no} 题` : '新增题目'}
        open={qOpen}
        onCancel={() => setQOpen(false)}
        onOk={saveQ}
        confirmLoading={saving}
        okText="保存"
        width={760}
        destroyOnHidden
      >
        <Form form={qForm} layout="vertical">
          <Space wrap>
            <Form.Item name="no" label="题号" style={{ width: 110 }} rules={[{ required: true, message: '请填写题号' }]}>
              <Input maxLength={20} placeholder="如：1 / 一.1" />
            </Form.Item>
            <Form.Item name="type" label="题型" style={{ width: 140 }}>
              <Select options={QUESTION_TYPES.map((t) => ({ value: t, label: t }))} />
            </Form.Item>
            <Form.Item name="score" label="分值" style={{ width: 110 }}>
              <InputNumber min={0} max={200} style={{ width: '100%' }} addonAfter="分" />
            </Form.Item>
            <Form.Item name="difficulty" label="难度" style={{ width: 120 }}>
              <Select options={DIFFICULTY_OPTIONS} />
            </Form.Item>
            <Form.Item name="key" label="重点题" valuePropName="checked" style={{ width: 90 }}>
              <Switch />
            </Form.Item>
          </Space>
          <Form.Item name="kpRefs" label="关联知识点" extra={nodes.length === 0 ? '未加载到远端知识图谱，可先保存题目，稍后再关联' : '来自远端知识图谱，仅保存引用与名称'}>
            <Select
              mode="multiple"
              allowClear
              placeholder="选择知识点"
              options={kpOptions}
              optionFilterProp="label"
              maxTagCount="responsive"
            />
          </Form.Item>
          <Form.Item name="stem" label="题干">
            <Input.TextArea rows={3} showCount />
          </Form.Item>
          <Form.Item name="answer" label="答案">
            <Input.TextArea rows={2} showCount />
          </Form.Item>
          <Form.Item name="analysis" label="解析">
            <Input.TextArea rows={3} showCount />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title="审核真题"
        open={reviewOpen}
        onCancel={() => setReviewOpen(false)}
        onOk={submitReview}
        confirmLoading={saving}
        okText="提交审核结果"
        destroyOnHidden
      >
        <Form form={reviewForm} layout="vertical">
          <Form.Item name="approve" label="审核结果" rules={[{ required: true }]}>
            <Radio.Group>
              <Radio.Button value>通过并归档</Radio.Button>
              <Radio.Button value={false}>驳回</Radio.Button>
            </Radio.Group>
          </Form.Item>
          <Form.Item noStyle shouldUpdate={(prev, next) => prev.approve !== next.approve}>
            {({ getFieldValue }) =>
              getFieldValue('approve') === false ? (
                <Form.Item name="remark" label="驳回意见" rules={[{ required: true, message: '驳回时必须填写审核意见' }]}>
                  <Input.TextArea rows={3} maxLength={500} showCount />
                </Form.Item>
              ) : (
                <Form.Item name="remark" label="审核意见（选填）">
                  <Input.TextArea rows={3} maxLength={500} showCount />
                </Form.Item>
              )
            }
          </Form.Item>
        </Form>
      </Modal>
    </Space>
  )
}
