import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import {
  Alert,
  App as AntApp,
  Button,
  Card,
  Descriptions,
  Drawer,
  Form,
  Input,
  Modal,
  Progress,
  Radio,
  Select,
  Space,
  Table,
  Tag,
  Typography,
} from 'antd'
import { ArrowDownOutlined, ArrowUpOutlined, PlusOutlined, ReloadOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import { LESSON_STATUS, lessonStatusMeta } from '../constants'
import { fetchPlans } from '../api/plan'
import {
  createLesson,
  deleteLesson,
  fetchLessonLogs,
  fetchLessons,
  reorderLessons,
  reviewLesson,
  submitLesson,
  withdrawLesson,
} from '../api/lesson'
import { useAuthStore } from '../store/auth'

const { Text } = Typography

const fmt = (value) => (value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-')

export default function LessonListPage() {
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()
  const { message, modal } = AntApp.useApp()
  const [form] = Form.useForm()
  const [reviewForm] = Form.useForm()
  const user = useAuthStore((s) => s.user)
  const canReview = user?.role === 'ADMIN' || user?.role === 'SUPERVISOR'

  const [plans, setPlans] = useState([])
  const [selectedPlanId, setSelectedPlanId] = useState(searchParams.get('planId') || '')
  const [lessons, setLessons] = useState([])
  const [loading, setLoading] = useState(false)
  const [statusFilter, setStatusFilter] = useState()

  const [createOpen, setCreateOpen] = useState(false)
  const [saving, setSaving] = useState(false)
  const [reviewOpen, setReviewOpen] = useState(false)
  const [reviewing, setReviewing] = useState(null)
  const [logsOpen, setLogsOpen] = useState(false)
  const [logs, setLogs] = useState([])
  const [logTitle, setLogTitle] = useState('')

  useEffect(() => {
    fetchPlans({ current: 1, pageSize: 100, status: 'APPROVED' })
      .then((result) => {
        setPlans(result.list)
        if (!selectedPlanId && result.list.length > 0) {
          setSelectedPlanId(result.list[0].id)
          setSearchParams({ planId: result.list[0].id }, { replace: true })
        }
      })
      .catch((e) => message.error(e.message))
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const load = useCallback(async () => {
    if (!selectedPlanId) {
      setLessons([])
      return
    }
    setLoading(true)
    try {
      const result = await fetchLessons({ planId: selectedPlanId, current: 1, pageSize: 50, status: statusFilter })
      setLessons(result.list)
    } catch (e) {
      message.error(e.message)
    } finally {
      setLoading(false)
    }
  }, [selectedPlanId, statusFilter, message])

  useEffect(() => {
    load()
  }, [load])

  const plan = plans.find((p) => p.id === selectedPlanId)

  const changePlan = (planId) => {
    setSelectedPlanId(planId)
    setSearchParams(planId ? { planId } : {}, { replace: true })
  }

  const openCreate = () => {
    form.resetFields()
    setCreateOpen(true)
  }

  const save = async () => {
    try {
      const values = await form.validateFields()
      setSaving(true)
      const created = await createLesson(selectedPlanId, values)
      message.success('课次已创建')
      setCreateOpen(false)
      navigate(`/lessons/${created.id}`)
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

  const move = async (index, offset) => {
    const target = index + offset
    if (target < 0 || target >= lessons.length) return
    const ids = lessons.map((item) => item.id)
    ;[ids[index], ids[target]] = [ids[target], ids[index]]
    try {
      await reorderLessons({ planId: selectedPlanId, ids })
      load()
    } catch (e) {
      message.error(e.message)
    }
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
      await reviewLesson(reviewing.id, values)
      message.success(values.approve ? '已审核定稿' : '已驳回')
      setReviewOpen(false)
      load()
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const openLogs = async (record) => {
    setLogTitle(record.title)
    setLogsOpen(true)
    setLogs([])
    try {
      setLogs(await fetchLessonLogs(record.id))
    } catch (e) {
      message.error(e.message)
    }
  }

  const columns = useMemo(
    () => [
      { title: '序号', dataIndex: 'seq', width: 70 },
      {
        title: '课次',
        dataIndex: 'title',
        render: (value, record) => (
          <Space orientation="vertical" size={0}>
            <Text strong>{value}</Text>
            {record.subjectRef && (
              <Text type="secondary" style={{ fontSize: 12 }}>{record.subjectRef}</Text>
            )}
          </Space>
        ),
      },
      {
        title: 'AI 知识点',
        width: 260,
        render: (_, record) => {
          const refs = record.knowledgeRefs || []
          if (!refs.length) return <Text type="secondary">未关联</Text>
          return (
            <Space size={[0, 4]} wrap>
              {refs.slice(0, 3).map((item) => (
                <Tag key={item.knowledgePointId} color="blue">
                  {item.knowledgePointName}
                </Tag>
              ))}
              {refs.length > 3 && <Tag>+{refs.length - 3}</Tag>}
            </Space>
          )
        },
      },
      {
        title: '状态',
        dataIndex: 'status',
        width: 100,
        render: (value) => {
          const meta = lessonStatusMeta(value)
          return <Tag color={meta.color}>{meta.label}</Tag>
        },
      },
      {
        title: '卡片进度',
        width: 180,
        render: (_, record) => {
          const percent = record.totalCards ? Math.round((record.completedCards / record.totalCards) * 100) : 0
          return (
            <Progress
              percent={percent}
              size="small"
              format={() => `${record.completedCards}/${record.totalCards}`}
            />
          )
        },
      },
      { title: '更新时间', dataIndex: 'updateAt', width: 150, render: fmt },
      {
        title: '操作',
        width: 360,
        render: (_, record, index) => {
          const editable = record.status === 'DRAFT' || record.status === 'FINAL'
          return (
            <Space size={4} wrap>
              <Button size="small" type="primary" ghost onClick={() => navigate(`/lessons/${record.id}`)}>
                备课
              </Button>
              {record.status === 'DRAFT' && (
                <Button
                  size="small"
                  type="primary"
                  onClick={() =>
                    confirmAction('提交审核', `确认提交《${record.title}》进入审核？`, () => submitLesson(record.id))
                  }
                >
                  提交
                </Button>
              )}
              {record.status === 'PENDING' && (
                <Button
                  size="small"
                  onClick={() =>
                    confirmAction('撤回课次', '撤回后恢复为草稿，确认撤回？', () => withdrawLesson(record.id))
                  }
                >
                  撤回
                </Button>
              )}
              {record.status === 'PENDING' && canReview && (
                <Button size="small" type="primary" onClick={() => openReview(record)}>
                  审核
                </Button>
              )}
              {editable && (
                <>
                  <Button size="small" icon={<ArrowUpOutlined />} onClick={() => move(index, -1)} />
                  <Button size="small" icon={<ArrowDownOutlined />} onClick={() => move(index, 1)} />
                </>
              )}
              <Button size="small" onClick={() => openLogs(record)}>日志</Button>
              {editable && (
                <Button
                  size="small"
                  danger
                  onClick={() =>
                    confirmAction('删除课次', `确认删除《${record.title}》？删除后不可恢复。`, () =>
                      deleteLesson(record.id),
                    )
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
    [canReview, lessons],
  )

  return (
    <Card variant="borderless">
      <div className="plan-toolbar">
        <Select
          placeholder="选择已发布方案"
          style={{ width: 360 }}
          value={selectedPlanId || undefined}
          onChange={changePlan}
          options={plans.map((p) => ({
            value: p.id,
            label: `${p.title}（${p.subject} · ${p.grade} · ${p.classType}）`,
          }))}
        />
        <Select
          allowClear
          placeholder="状态"
          style={{ width: 120 }}
          value={statusFilter}
          onChange={setStatusFilter}
          options={LESSON_STATUS.map((s) => ({ value: s.value, label: s.label }))}
        />
        <span className="spacer" />
        <Button icon={<ReloadOutlined />} onClick={load}>刷新</Button>
        <Button type="primary" icon={<PlusOutlined />} disabled={!selectedPlanId} onClick={openCreate}>
          新建课次
        </Button>
      </div>

      {plans.length === 0 ? (
        <Alert type="info" showIcon message="暂无已发布方案" description="请先在「班课方案」中创建并发布方案，发布后即可维护课次。" />
      ) : (
        <>
          {plan && (
            <Descriptions size="small" column={4} style={{ marginBottom: 12 }}>
              <Descriptions.Item label="方案">{plan.title}</Descriptions.Item>
              <Descriptions.Item label="学科">{plan.subject}</Descriptions.Item>
              <Descriptions.Item label="年级">{plan.grade}</Descriptions.Item>
              <Descriptions.Item label="班型">{plan.classType}</Descriptions.Item>
              <Descriptions.Item label="课次">
                已排 {plan.lessonCount || 0} 次 / 计划 {plan.classHours || 0} 课时（单方案最多 20 节）
              </Descriptions.Item>
            </Descriptions>
          )}
          <Table
            rowKey="id"
            size="middle"
            loading={loading}
            dataSource={lessons}
            columns={columns}
            pagination={false}
            locale={{ emptyText: '该方案下还没有课次，点击右上角「新建课次」开始备课' }}
          />
        </>
      )}

      <Modal
        title="新建课次"
        open={createOpen}
        onCancel={() => setCreateOpen(false)}
        onOk={save}
        confirmLoading={saving}
        okText="创建并备课"
        destroyOnHidden
      >
        <Form form={form} layout="vertical">
          <Form.Item name="title" label="课次标题" rules={[{ required: true, message: '请填写课次标题' }]}>
            <Input maxLength={200} placeholder="如：第 1 讲 有理数与数轴" />
          </Form.Item>
          <Form.Item name="totalGoal" label="课程总目标">
            <Input.TextArea rows={3} maxLength={2000} showCount placeholder="本课次要达到的整体目标" />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title={`审核课次：${reviewing?.title || ''}`}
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
              <Radio.Button value>通过并定稿</Radio.Button>
              <Radio.Button value={false}>驳回</Radio.Button>
            </Radio.Group>
          </Form.Item>
          <Form.Item noStyle shouldUpdate={(prev, next) => prev.approve !== next.approve}>
            {({ getFieldValue }) =>
              getFieldValue('approve') === false ? (
                <Form.Item name="remark" label="驳回意见" rules={[{ required: true, message: '驳回时必须填写审核意见' }]}>
                  <Input.TextArea rows={3} maxLength={500} showCount placeholder="说明需要修改的地方" />
                </Form.Item>
              ) : (
                <Form.Item name="remark" label="审核意见（选填）">
                  <Input.TextArea rows={3} maxLength={500} showCount placeholder="通过时可补充说明" />
                </Form.Item>
              )
            }
          </Form.Item>
        </Form>
      </Modal>

      <Drawer title={`课次日志：${logTitle}`} open={logsOpen} size="large" onClose={() => setLogsOpen(false)}>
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
