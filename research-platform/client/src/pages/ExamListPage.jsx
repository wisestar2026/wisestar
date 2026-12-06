import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  App as AntApp,
  Button,
  Card,
  Descriptions,
  Drawer,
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
import { PlusOutlined, ReloadOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import {
  EXAM_STATUS,
  EXAM_TYPES,
  GRADES,
  SEMESTERS,
  SUBJECTS,
  examStatusMeta,
} from '../constants'
import { fetchPlans } from '../api/plan'
import {
  bindExamPlan,
  createExam,
  deleteExam,
  fetchExamLogs,
  fetchExams,
  reviewExam,
  submitExam,
  updateExam,
} from '../api/exam'
import { useAuthStore } from '../store/auth'

const { Text } = Typography

const fmt = (value) => (value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-')
const semesterLabel = (value) => SEMESTERS.find((s) => s.value === value)?.label || value || '-'

export default function ExamListPage() {
  const navigate = useNavigate()
  const { message, modal } = AntApp.useApp()
  const [form] = Form.useForm()
  const [reviewForm] = Form.useForm()
  const [bindForm] = Form.useForm()
  const user = useAuthStore((s) => s.user)
  const canReview = user?.role === 'ADMIN' || user?.role === 'SUPERVISOR'

  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [current, setCurrent] = useState(1)
  const [pageSize] = useState(20)
  const [loading, setLoading] = useState(false)
  const [filters, setFilters] = useState({ semester: undefined, grade: undefined, subject: undefined, status: undefined, keyword: undefined })

  const [editOpen, setEditOpen] = useState(false)
  const [editing, setEditing] = useState(null)
  const [saving, setSaving] = useState(false)
  const [reviewOpen, setReviewOpen] = useState(false)
  const [reviewing, setReviewing] = useState(null)
  const [bindOpen, setBindOpen] = useState(false)
  const [binding, setBinding] = useState(null)
  const [plans, setPlans] = useState([])
  const [logsOpen, setLogsOpen] = useState(false)
  const [logs, setLogs] = useState([])
  const [logTitle, setLogTitle] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    try {
      const result = await fetchExams({ current, pageSize, ...filters })
      setRows(result.list)
      setTotal(result.total)
    } catch (e) {
      message.error(e.message)
    } finally {
      setLoading(false)
    }
  }, [current, pageSize, filters, message])

  useEffect(() => {
    load()
  }, [load])

  const applyFilter = (patch) => {
    setCurrent(1)
    setFilters((prev) => ({ ...prev, ...patch }))
  }

  const openCreate = () => {
    setEditing(null)
    form.resetFields()
    form.setFieldsValue({ semester: SEMESTERS[0].value, totalScore: 100, examType: '期末' })
    setEditOpen(true)
  }

  const openEdit = (record) => {
    setEditing(record)
    form.setFieldsValue(record)
    setEditOpen(true)
  }

  const save = async () => {
    try {
      const values = await form.validateFields()
      setSaving(true)
      if (editing) {
        await updateExam(editing.id, values)
      } else {
        const created = await createExam(values)
        message.success('试卷已创建，请录入题目')
        setEditOpen(false)
        navigate(`/exams/${created.id}`)
        return
      }
      message.success('已保存')
      setEditOpen(false)
      load()
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const confirmAction = (title, content, action) => {
    modal.confirm({
      title,
      content,
      okText: '确定',
      cancelText: '取消',
      onOk: async () => {
        try {
          await action()
          message.success('操作成功')
          load()
        } catch (e) {
          message.error(e.message)
          throw e
        }
      },
    })
  }

  const openReview = (record) => {
    setReviewing(record)
    reviewForm.resetFields()
    reviewForm.setFieldsValue({ approve: true, remark: '' })
    setReviewOpen(true)
  }

  const submitReview = async () => {
    try {
      const values = await reviewForm.validateFields()
      setSaving(true)
      await reviewExam(reviewing.id, values)
      message.success(values.approve ? '已审核归档' : '已驳回')
      setReviewOpen(false)
      load()
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const openBind = async (record) => {
    setBinding(record)
    bindForm.resetFields()
    bindForm.setFieldsValue({ planId: record.planId || undefined })
    setBindOpen(true)
    try {
      const result = await fetchPlans({ current: 1, pageSize: 100, status: 'APPROVED' })
      setPlans(result.list)
    } catch (e) {
      message.error(e.message)
    }
  }

  const submitBind = async () => {
    try {
      const values = await bindForm.validateFields()
      setSaving(true)
      await bindExamPlan(binding.id, values.planId)
      message.success('已绑定班课方案')
      setBindOpen(false)
      load()
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const openLogs = async (record) => {
    setLogTitle(record.name)
    setLogsOpen(true)
    setLogs([])
    try {
      setLogs(await fetchExamLogs(record.id))
    } catch (e) {
      message.error(e.message)
    }
  }

  const columns = useMemo(
    () => [
      {
        title: '试卷',
        dataIndex: 'name',
        render: (value, record) => (
          <Space orientation="vertical" size={0}>
            <Text strong>{value}</Text>
            <Text type="secondary" style={{ fontSize: 12 }}>
              {[record.district, record.school].filter(Boolean).join(' · ') || '未填写地区/学校'}
            </Text>
          </Space>
        ),
      },
      {
        title: '学段',
        width: 190,
        render: (_, r) => (
          <Space orientation="vertical" size={0}>
            <Text style={{ fontSize: 12 }}>{semesterLabel(r.semester)}</Text>
            <Text type="secondary" style={{ fontSize: 12 }}>
              {[r.grade, r.subject, r.examType].filter(Boolean).join(' · ') || '-'}
            </Text>
          </Space>
        ),
      },
      {
        title: '题量 / 分值',
        width: 120,
        render: (_, r) => (
          <Space orientation="vertical" size={0}>
            <Text>{r.questionCount} 题</Text>
            <Text type="secondary" style={{ fontSize: 12 }}>
              {r.actualScore ?? 0} / {r.totalScore ?? 0} 分
            </Text>
          </Space>
        ),
      },
      {
        title: '状态',
        dataIndex: 'status',
        width: 100,
        render: (value) => {
          const meta = examStatusMeta(value)
          return <Tag color={meta.color}>{meta.label}</Tag>
        },
      },
      { title: '更新时间', dataIndex: 'updateAt', width: 150, render: fmt },
      {
        title: '操作',
        width: 340,
        render: (_, record) => {
          const editable = record.status === 'DRAFT'
          return (
            <Space size={4} wrap>
              <Button size="small" type="primary" ghost onClick={() => navigate(`/exams/${record.id}`)}>
                {editable ? '录入题目' : '查看题目'}
              </Button>
              {editable && <Button size="small" onClick={() => openEdit(record)}>编辑</Button>}
              {editable && (
                <Button
                  size="small"
                  type="primary"
                  onClick={() =>
                    confirmAction('提交审核', `确认提交《${record.name}》进入审核？`, () => submitExam(record.id))
                  }
                >
                  提交
                </Button>
              )}
              {record.status === 'PENDING' && canReview && (
                <Button size="small" type="primary" onClick={() => openReview(record)}>审核</Button>
              )}
              {record.status === 'ARCHIVED' && (
                <Button size="small" onClick={() => openBind(record)}>绑定方案</Button>
              )}
              <Button size="small" onClick={() => openLogs(record)}>日志</Button>
              {editable && (
                <Button
                  size="small"
                  danger
                  onClick={() =>
                    confirmAction('删除试卷', `确认删除《${record.name}》及其全部题目？`, () => deleteExam(record.id))
                  }
                >
                  删除
                </Button>
              )}
            </Space>
          )
        },
      },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [canReview],
  )

  return (
    <Card variant="borderless">
      <div className="plan-toolbar">
        <Select
          allowClear
          placeholder="学期"
          style={{ width: 220 }}
          value={filters.semester}
          onChange={(v) => applyFilter({ semester: v })}
          options={SEMESTERS}
        />
        <Select
          allowClear
          placeholder="年级"
          style={{ width: 120 }}
          value={filters.grade}
          onChange={(v) => applyFilter({ grade: v })}
          options={GRADES.map((g) => ({ value: g, label: g }))}
        />
        <Select
          allowClear
          placeholder="学科"
          style={{ width: 110 }}
          value={filters.subject}
          onChange={(v) => applyFilter({ subject: v })}
          options={SUBJECTS.map((s) => ({ value: s, label: s }))}
        />
        <Select
          allowClear
          placeholder="状态"
          style={{ width: 120 }}
          value={filters.status}
          onChange={(v) => applyFilter({ status: v })}
          options={EXAM_STATUS.map((s) => ({ value: s.value, label: s.label }))}
        />
        <Input.Search
          allowClear
          placeholder="试卷名称 / 学校 / 地区"
          style={{ width: 220 }}
          onSearch={(v) => applyFilter({ keyword: v || undefined })}
        />
        <span className="spacer" />
        <Button icon={<ReloadOutlined />} onClick={load}>刷新</Button>
        <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>新建真题</Button>
      </div>

      <Table
        rowKey="id"
        size="middle"
        loading={loading}
        dataSource={rows}
        columns={columns}
        pagination={{ current, pageSize, total, showSizeChanger: false, onChange: setCurrent }}
        locale={{ emptyText: '暂无真题，点击右上角「新建真题」开始录入' }}
      />

      <Modal
        title={editing ? '编辑真题信息' : '新建真题'}
        open={editOpen}
        onCancel={() => setEditOpen(false)}
        onOk={save}
        confirmLoading={saving}
        okText={editing ? '保存' : '创建并录入'}
        width={720}
        destroyOnHidden
      >
        <Form form={form} layout="vertical">
          <Form.Item name="name" label="试卷名称" rules={[{ required: true, message: '请填写试卷名称' }]}>
            <Input maxLength={200} placeholder="如：2026 春 七年级数学期末卷" />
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
            <Input maxLength={500} placeholder="可粘贴 PDF 链接；文件上传后续接入" />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title={`审核真题：${reviewing?.name || ''}`}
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

      <Modal
        title={`绑定班课方案：${binding?.name || ''}`}
        open={bindOpen}
        onCancel={() => setBindOpen(false)}
        onOk={submitBind}
        confirmLoading={saving}
        okText="保存绑定"
        destroyOnHidden
      >
        <Form form={bindForm} layout="vertical">
          <Form.Item name="planId" label="选择已发布方案" rules={[{ required: true, message: '请选择方案' }]}>
            <Select
              placeholder="选择方案"
              options={plans.map((p) => ({ value: p.id, label: `${p.title}（${p.subject} · ${p.grade}）` }))}
            />
          </Form.Item>
        </Form>
      </Modal>

      <Drawer title={`流转日志：${logTitle}`} open={logsOpen} size="large" onClose={() => setLogsOpen(false)}>
        <Descriptions column={1} size="small" bordered>
          {logs.map((log) => (
            <Descriptions.Item
              key={log.id}
              label={
                <Space orientation="vertical" size={0}>
                  <Text strong>{log.action}</Text>
                  <Text type="secondary" style={{ fontSize: 12 }}>{fmt(log.createAt)}</Text>
                </Space>
              }
            >
              <Space orientation="vertical" size={0}>
                <Text>{log.operatorName || '-'}</Text>
                <Text type="secondary" style={{ fontSize: 12 }}>
                  {log.fromStatus || '-'} → {log.toStatus || '-'}
                </Text>
                {log.remark && <Text type="secondary" style={{ fontSize: 12 }}>{log.remark}</Text>}
              </Space>
            </Descriptions.Item>
          ))}
        </Descriptions>
      </Drawer>
    </Card>
  )
}
