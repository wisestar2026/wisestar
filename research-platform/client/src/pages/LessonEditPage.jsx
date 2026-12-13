import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import {
  Alert,
  App as AntApp,
  Button,
  Card,
  Form,
  Input,
  InputNumber,
  Modal,
  Progress,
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
  PlusOutlined,
} from '@ant-design/icons'
import { lessonStatusMeta } from '../constants'
import {
  fetchLesson,
  reviewLesson,
  submitLesson,
  updateLesson,
  withdrawLesson,
} from '../api/lesson'
import { createCard, deleteCard, fetchCards, reorderCards, updateCard } from '../api/card'
import { fetchResources } from '../api/resource'
import { fetchPlan } from '../api/plan'
import { fetchRemoteChapters, fetchRemoteKnowledgePoints, fetchRemoteSubjects } from '../api/remote'
import { useAuthStore } from '../store/auth'

const { Text, Title } = Typography

const termOfSemester = (semester) => {
  const suffix = String(semester || '').split('-').pop()
  if (suffix === '1') return '上'
  if (suffix === '2') return '下'
  return undefined
}

export default function LessonEditPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const { message, modal } = AntApp.useApp()
  const user = useAuthStore((s) => s.user)
  const canReview = user?.role === 'ADMIN' || user?.role === 'SUPERVISOR'

  const [form] = Form.useForm()
  const [cardForm] = Form.useForm()
  const [reviewForm] = Form.useForm()

  const [lesson, setLesson] = useState(null)
  const [cards, setCards] = useState([])
  const [resources, setResources] = useState([])
  const [plan, setPlan] = useState(null)
  const [remoteSubjects, setRemoteSubjects] = useState([])
  const [chapters, setChapters] = useState([])
  const [chapterId, setChapterId] = useState()
  const [knowledgePoints, setKnowledgePoints] = useState([])
  const [pickedKpIds, setPickedKpIds] = useState([])
  const [knowledgeRefs, setKnowledgeRefs] = useState([])
  const [knowledgeLoading, setKnowledgeLoading] = useState(false)
  const [remoteError, setRemoteError] = useState('')
  const [loading, setLoading] = useState(false)
  const [saving, setSaving] = useState(false)
  const [cardOpen, setCardOpen] = useState(false)
  const [editingCard, setEditingCard] = useState(null)
  const [reviewOpen, setReviewOpen] = useState(false)

  const editable = lesson && lesson.status !== 'PENDING'

  const load = useCallback(async () => {
    setLoading(true)
    try {
      const [detail, cardList] = await Promise.all([fetchLesson(id), fetchCards(id)])
      setLesson(detail)
      setCards(cardList)
      setKnowledgeRefs(detail.knowledgeRefs || [])
      form.setFieldsValue({ ...detail, resourceRefs: (detail.resourceRefs || []).map((item) => item.id) })
      fetchPlan(detail.planId).then(setPlan).catch(() => setPlan(null))
    } catch (e) {
      message.error(e.message)
    } finally {
      setLoading(false)
    }
  }, [id, form, message])

  useEffect(() => {
    load()
  }, [load])

  useEffect(() => {
    fetchResources({ current: 1, pageSize: 200 })
      .then((data) => setResources(data.list))
      .catch(() => setResources([]))
  }, [])

  useEffect(() => {
    fetchRemoteSubjects()
      .then(setRemoteSubjects)
      .catch(() => setRemoteError('主站暂时不可用，无法加载 AI 自习室教材章节'))
  }, [])

  const subjectId = useMemo(() => {
    if (!plan || !remoteSubjects.length) return undefined
    return remoteSubjects.find((item) => item.name === plan.subject)?.id
  }, [plan, remoteSubjects])

  const term = useMemo(() => termOfSemester(plan?.semester), [plan])

  useEffect(() => {
    if (!plan || !subjectId) {
      setChapters([])
      return undefined
    }
    let active = true
    fetchRemoteChapters({ subjectId, grade: plan.grade })
      .then((list) => {
        if (!active) return
        const matched = term
          ? list.filter((item) => !item.term || item.term.startsWith(term))
          : list
        setChapters(matched)
        setRemoteError('')
      })
      .catch(() => {
        if (active) setRemoteError('主站暂时不可用，无法加载 AI 自习室教材章节')
      })
    return () => {
      active = false
    }
  }, [plan, subjectId, term])

  useEffect(() => {
    if (!chapterId) {
      setKnowledgePoints([])
      setPickedKpIds([])
      return undefined
    }
    let active = true
    setKnowledgeLoading(true)
    fetchRemoteKnowledgePoints({ chapterId })
      .then((list) => {
        if (active) setKnowledgePoints(list)
      })
      .catch(() => {
        if (active) {
          setKnowledgePoints([])
          setRemoteError('主站暂时不可用，无法加载 AI 自习室知识点')
        }
      })
      .finally(() => {
        if (active) setKnowledgeLoading(false)
      })
    return () => {
      active = false
    }
  }, [chapterId, plan, term])

  const completed = cards.filter((card) => card.completed).length
  const percent = cards.length ? Math.round((completed / cards.length) * 100) : 0

  const addKnowledgeRefs = () => {
    const chapter = chapters.find((item) => item.id === chapterId)
    if (!chapter) return
    const additions = knowledgePoints
      .filter((item) => pickedKpIds.includes(item.id))
      .map((item) => ({
        chapterId: chapter.id,
        chapterName: chapter.name,
        sectionId: item.sectionId,
        sectionName: item.sectionName,
        knowledgePointId: item.id,
        knowledgePointName: item.name,
        subjectName: item.subjectName || plan?.subject,
      }))
    setKnowledgeRefs((prev) => {
      const seen = new Set(prev.map((item) => item.knowledgePointId))
      return [...prev, ...additions.filter((item) => !seen.has(item.knowledgePointId))]
    })
    setPickedKpIds([])
  }

  const removeKnowledgeRef = (knowledgePointId) => {
    setKnowledgeRefs((prev) => prev.filter((item) => item.knowledgePointId !== knowledgePointId))
  }

  const composeUrl = (ref) => {
    const query = new URLSearchParams({
      name: ref ? `${lesson.title} · ${ref.knowledgePointName} 练习卷` : `${lesson.title} 练习卷`,
      source: ref ? 'REMOTE' : 'EXAM',
    })
    if (ref) query.set('kp', ref.knowledgePointName)
    if (plan?.subject) query.set('subject', plan.subject)
    if (plan?.grade) query.set('grade', plan.grade)
    if (plan?.semester) query.set('semester', plan.semester)
    return `/papers/new?${query.toString()}`
  }

  const saveInfo = async () => {
    try {
      const values = await form.validateFields()
      setSaving(true)
      const wasFinal = lesson.status === 'FINAL'
      const { resourceRefs, ...rest } = values
      await updateLesson(id, { ...rest, resourceIds: resourceRefs, knowledgeRefs })
      await load()
      message.success(wasFinal ? '已保存，定稿状态重置为草稿，请重新提交审核' : '课次信息已保存')
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const openCreateCard = () => {
    setEditingCard(null)
    cardForm.resetFields()
    cardForm.setFieldsValue({ minutes: 20 })
    setCardOpen(true)
  }

  const openEditCard = (card) => {
    setEditingCard(card)
    cardForm.setFieldsValue(card)
    setCardOpen(true)
  }

  const saveCard = async () => {
    try {
      const values = await cardForm.validateFields()
      setSaving(true)
      if (editingCard) {
        await updateCard(editingCard.id, values)
      } else {
        await createCard(id, values)
      }
      setCardOpen(false)
      await load()
      message.success('卡片已保存')
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const removeCard = (card) => {
    modal.confirm({
      title: '删除知识点卡片',
      content: `确认删除卡片《${card.name}》？`,
      okText: '删除',
      okButtonProps: { danger: true },
      cancelText: '取消',
      onOk: async () => {
        try {
          await deleteCard(card.id)
          await load()
          message.success('已删除')
        } catch (e) {
          message.error(e.message)
          throw e
        }
      },
    })
  }

  const moveCard = async (index, offset) => {
    const target = index + offset
    if (target < 0 || target >= cards.length) return
    const ids = cards.map((item) => item.id)
    ;[ids[index], ids[target]] = [ids[target], ids[index]]
    try {
      await reorderCards({ lessonId: id, ids })
      await load()
    } catch (e) {
      message.error(e.message)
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
          await load()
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
      await reviewLesson(id, values)
      message.success(values.approve ? '已审核定稿' : '已驳回')
      setReviewOpen(false)
      await load()
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const columns = useMemo(
    () => [
      { title: '顺序', dataIndex: 'sortNo', width: 70 },
      {
        title: '卡片',
        dataIndex: 'name',
        render: (value, record) => (
          <Space orientation="vertical" size={0}>
            <Text strong>{value}</Text>
            {record.objectives && (
              <Text type="secondary" style={{ fontSize: 12 }} ellipsis>
                {record.objectives}
              </Text>
            )}
          </Space>
        ),
      },
      { title: '时长', dataIndex: 'minutes', width: 90, render: (value) => `${value || 0} 分钟` },
      {
        title: '完成度',
        dataIndex: 'completed',
        width: 100,
        render: (value) => (value ? <Tag color="green">已完成</Tag> : <Tag color="gold">待完善</Tag>),
      },
      {
        title: '操作',
        width: 260,
        render: (_, record, index) =>
          editable ? (
            <Space size={4} wrap>
              <Button size="small" onClick={() => openEditCard(record)}>编辑</Button>
              <Button size="small" icon={<ArrowUpOutlined />} onClick={() => moveCard(index, -1)} />
              <Button size="small" icon={<ArrowDownOutlined />} onClick={() => moveCard(index, 1)} />
              <Button size="small" danger onClick={() => removeCard(record)}>删除</Button>
            </Space>
          ) : (
            <Text type="secondary">审核中不可修改</Text>
          ),
      },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [editable, cards],
  )

  if (!lesson) {
    return (
      <Card variant="borderless" loading={loading}>
        <Text type="secondary">加载中…</Text>
      </Card>
    )
  }

  const meta = lessonStatusMeta(lesson.status)

  return (
    <Space orientation="vertical" size={16} style={{ width: '100%' }}>
      <Card variant="borderless">
        <div className="plan-toolbar">
          <Button icon={<ArrowLeftOutlined />} onClick={() => navigate(`/lessons?planId=${lesson.planId}`)}>
            返回课次列表
          </Button>
          <Title level={5} style={{ margin: 0 }}>
            第 {lesson.seq} 讲 · {lesson.title}
          </Title>
          <Tag color={meta.color}>{meta.label}</Tag>
          <span className="spacer" />
          <Button onClick={() => navigate(composeUrl(knowledgeRefs[0]))}>去组卷</Button>
          {lesson.status === 'DRAFT' && (
            <Button
              type="primary"
              onClick={() =>
                confirmAction('提交审核', `确认提交《${lesson.title}》进入审核？`, () => submitLesson(id))
              }
            >
              提交审核
            </Button>
          )}
          {lesson.status === 'PENDING' && (
            <Button
              onClick={() =>
                confirmAction('撤回课次', '撤回后恢复为草稿，确认撤回？', () => withdrawLesson(id))
              }
            >
              撤回
            </Button>
          )}
          {lesson.status === 'PENDING' && canReview && (
            <Button type="primary" onClick={openReview}>审核</Button>
          )}
        </div>
        {lesson.reviewRemark && (
          <Alert
            style={{ marginTop: 8 }}
            type={lesson.status === 'DRAFT' && lesson.approveBy ? 'warning' : 'info'}
            showIcon
            message="审核意见"
            description={lesson.reviewRemark}
          />
        )}
      </Card>

      <Card
        variant="borderless"
        title="课次信息"
        extra={editable ? <Button type="primary" loading={saving} onClick={saveInfo}>保存信息</Button> : null}
      >
        <Form form={form} layout="vertical" disabled={!editable}>
          <Form.Item name="title" label="课次标题" rules={[{ required: true, message: '请填写课次标题' }]}>
            <Input maxLength={200} />
          </Form.Item>
          <Form.Item name="subjectRef" label="课本篇目 / 教材章节" style={{ maxWidth: 480 }}>
            <Input maxLength={255} placeholder="如：人教版七年级上册 第一章 / 某篇课文" />
          </Form.Item>
          <Form.Item name="totalGoal" label="课程总目标">
            <Input.TextArea rows={3} maxLength={2000} showCount />
          </Form.Item>
          <Form.Item name="boardOutline" label="板书提纲">
            <Input.TextArea rows={4} maxLength={4000} showCount />
          </Form.Item>
          <Form.Item name="attachments" label="课程附件 / 资源链接">
            <Input.TextArea rows={2} maxLength={4000} showCount placeholder="链接或资料说明，多个可换行" />
          </Form.Item>
          <Form.Item name="resourceRefs" label="关联资源（来自资源导航）">
            <Select
              mode="multiple"
              allowClear
              showSearch
              optionFilterProp="label"
              placeholder="选择要关联到本课次的外部资源"
              options={resources.map((item) => ({
                value: item.id,
                label: `${item.name}${item.category ? `（${item.category}）` : ''}`,
              }))}
            />
          </Form.Item>
          <Form.Item name="homework" label="整课作业">
            <Input.TextArea rows={2} maxLength={4000} showCount />
          </Form.Item>
        </Form>
      </Card>

      <Card
        variant="borderless"
        title="AI 自习室知识点"
        extra={
          editable ? (
            <Button type="primary" loading={saving} onClick={saveInfo}>
              保存关联
            </Button>
          ) : (
            <Text type="secondary">审核中不可修改</Text>
          )
        }
      >
        <Text type="secondary" style={{ fontSize: 12 }}>
          按方案学科、年级自动匹配主站教材章节；选中知识点后可在此查看，并直接进入远端题库选题组卷。
        </Text>
        {remoteError && <Alert type="warning" showIcon style={{ margin: '8px 0' }} message={remoteError} />}
        {!remoteError && plan && subjectId && chapters.length === 0 && (
          <Alert
            type="info"
            showIcon
            style={{ margin: '8px 0' }}
            message="主站暂无该学科/年级的教材章节"
            description="可先到 AI 自习室后台补全章节与知识点，或直接去组卷按关键词选题。"
          />
        )}
        <Space wrap style={{ marginTop: 12 }}>
          <Select
            showSearch
            allowClear
            disabled={!editable}
            placeholder="选择教材章节"
            style={{ width: 360 }}
            value={chapterId}
            onChange={setChapterId}
            optionFilterProp="label"
            options={chapters.map((item) => ({
              value: item.id,
              label: `${item.name}${item.sectionCount ? `（${item.sectionCount} 小节）` : ''}`,
            }))}
          />
          <Select
            mode="multiple"
            allowClear
            disabled={!editable || !chapterId}
            loading={knowledgeLoading}
            placeholder={chapterId ? '选择本章节下的知识点' : '请先选择章节'}
            style={{ width: 420 }}
            value={pickedKpIds}
            onChange={setPickedKpIds}
            optionFilterProp="label"
            options={knowledgePoints.map((item) => ({
              value: item.id,
              label: item.sectionName ? `${item.sectionName} / ${item.name}` : item.name,
            }))}
          />
          <Button icon={<PlusOutlined />} disabled={!editable || !pickedKpIds.length} onClick={addKnowledgeRefs}>
            添加关联
          </Button>
        </Space>
        <Table
          rowKey="knowledgePointId"
          size="small"
          style={{ marginTop: 12 }}
          dataSource={knowledgeRefs}
          pagination={false}
          locale={{ emptyText: '还没有关联知识点，选择章节和知识点后点击「添加关联」' }}
          columns={[
            { title: '章节', dataIndex: 'chapterName', width: 220 },
            { title: '小节', dataIndex: 'sectionName', width: 200 },
            { title: '知识点', dataIndex: 'knowledgePointName' },
            {
              title: '操作',
              width: 170,
              render: (_, record) => (
                <Space size={4}>
                  <Button size="small" type="link" onClick={() => navigate(composeUrl(record))}>
                    用此知识点组卷
                  </Button>
                  {editable && (
                    <Button size="small" danger type="link" onClick={() => removeKnowledgeRef(record.knowledgePointId)}>
                      移除
                    </Button>
                  )}
                </Space>
              ),
            },
          ]}
        />
      </Card>

      <Card variant="borderless" title={`知识点卡片（${completed}/${cards.length} 已完成）`}>
        <div className="plan-toolbar" style={{ marginBottom: 12 }}>
          <div style={{ minWidth: 260, flex: 1 }}>
            <Progress percent={percent} status={percent === 100 ? 'success' : 'active'} />
          </div>
          <span className="spacer" />
          <Button type="primary" icon={<PlusOutlined />} disabled={!editable} onClick={openCreateCard}>
            新增卡片
          </Button>
        </div>
        <Text type="secondary" style={{ fontSize: 12 }}>
          卡片必填项（名称、时长、学情预判、学习目标、题型清单、授课策略）齐全后自动标记为「已完成」；
          例题 / 随堂练习 / 课后作业将在题库与组卷模块接入后挂载。
        </Text>
        <Table
          rowKey="id"
          size="middle"
          style={{ marginTop: 12 }}
          dataSource={cards}
          columns={columns}
          pagination={false}
          loading={loading}
          locale={{ emptyText: '还没有知识点卡片，点击「新增卡片」开始' }}
        />
      </Card>

      <Modal
        title={editingCard ? '编辑知识点卡片' : '新增知识点卡片'}
        open={cardOpen}
        onCancel={() => setCardOpen(false)}
        onOk={saveCard}
        confirmLoading={saving}
        okText="保存"
        width={720}
        destroyOnHidden
      >
        <Form form={cardForm} layout="vertical">
          <Space.Compact block>
            <Form.Item
              name="name"
              label="卡片名称"
              rules={[{ required: true, message: '请填写卡片名称' }]}
              style={{ flex: 3, marginRight: 8 }}
            >
              <Input maxLength={200} placeholder="如：一元一次方程的概念" />
            </Form.Item>
            <Form.Item name="minutes" label="预计时长" style={{ flex: 1 }}>
              <InputNumber min={0} max={600} style={{ width: '100%' }} addonAfter="分钟" />
            </Form.Item>
          </Space.Compact>
          <Form.Item name="preAssess" label="前置学情预判">
            <Input.TextArea rows={2} maxLength={2000} showCount placeholder="学生已掌握 / 易混淆点" />
          </Form.Item>
          <Form.Item name="objectives" label="可观测学习目标">
            <Input.TextArea rows={2} maxLength={2000} showCount placeholder="学完后学生能够……" />
          </Form.Item>
          <Form.Item name="questionTypes" label="需攻克题型清单">
            <Input.TextArea rows={2} maxLength={2000} showCount placeholder="如：概念辨析、解方程、应用题" />
          </Form.Item>
          <Form.Item name="strategies" label="教学设计与授课策略">
            <Input.TextArea rows={3} maxLength={4000} showCount placeholder="讲解步骤、互动方式、易错点处理" />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title={`审核课次：${lesson.title}`}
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
