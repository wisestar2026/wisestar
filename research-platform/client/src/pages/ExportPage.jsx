import { useCallback, useEffect, useState } from 'react'
import {
  Alert,
  App as AntApp,
  Button,
  Card,
  Radio,
  Select,
  Space,
  Table,
  Tag,
  Typography,
} from 'antd'
import { DownloadOutlined, FileTextOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import { EXPORT_DOC_TYPES, exportDocTypeMeta } from '../constants'
import { fetchPlans } from '../api/plan'
import { fetchLessons } from '../api/lesson'
import {
  createParentExport,
  createTeacherExport,
  downloadExport,
  fetchExports,
} from '../api/export'

const { Text, Title } = Typography

const fmt = (value) => (value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-')

function saveBlob(blob, fileName) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}

export default function ExportPage() {
  const { message } = AntApp.useApp()
  const [plans, setPlans] = useState([])
  const [planId, setPlanId] = useState(null)
  const [lessons, setLessons] = useState([])
  const [lessonIds, setLessonIds] = useState([])
  const [docType, setDocType] = useState('TEACHER')
  const [generating, setGenerating] = useState(false)

  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [current, setCurrent] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [loading, setLoading] = useState(false)

  const loadPlans = useCallback(async () => {
    try {
      const data = await fetchPlans({ current: 1, pageSize: 200, status: 'APPROVED' })
      setPlans(data.list)
    } catch (e) {
      message.error(e.message)
    }
  }, [message])

  const loadRecords = useCallback(async () => {
    setLoading(true)
    try {
      const data = await fetchExports({ current, pageSize })
      setRows(data.list)
      setTotal(data.total)
    } catch (e) {
      message.error(e.message)
    } finally {
      setLoading(false)
    }
  }, [current, pageSize, message])

  useEffect(() => {
    loadPlans()
  }, [loadPlans])

  useEffect(() => {
    loadRecords()
  }, [loadRecords])

  const choosePlan = async (value) => {
    setPlanId(value)
    setLessons([])
    setLessonIds([])
    if (!value) return
    try {
      const data = await fetchLessons({ planId: value, current: 1, pageSize: 50 })
      setLessons(data.list)
      setLessonIds(data.list.map((item) => item.id))
    } catch (e) {
      message.error(e.message)
    }
  }

  const generate = async () => {
    if (!planId) {
      message.warning('请选择教学方案')
      return
    }
    if (!lessonIds.length) {
      message.warning('请至少选择一个课次')
      return
    }
    setGenerating(true)
    try {
      const payload = { planId, lessonIds, docType }
      const record = docType === 'TEACHER' ? await createTeacherExport(payload) : await createParentExport(payload)
      const blob = await downloadExport(record.id)
      const prefix = docType === 'TEACHER' ? '教学方案-教师版-' : '教学方案-家长版-'
      saveBlob(blob, `${prefix}${record.id}.html`)
      message.success('文档已生成并开始下载')
      loadRecords()
    } catch (e) {
      message.error(e.message)
    } finally {
      setGenerating(false)
    }
  }

  const download = async (record) => {
    try {
      const blob = await downloadExport(record.id)
      const prefix = record.docType === 'TEACHER' ? '教学方案-教师版-' : '教学方案-家长版-'
      saveBlob(blob, `${prefix}${record.id}.html`)
    } catch (e) {
      message.error(e.message)
    }
  }

  const columns = [
    {
      title: '文档类型',
      dataIndex: 'docType',
      width: 110,
      render: (value) => {
        const meta = exportDocTypeMeta(value)
        return <Tag color={meta.color}>{meta.label}</Tag>
      },
    },
    {
      title: '导出类型',
      dataIndex: 'exportType',
      width: 110,
      render: (value) => (value === 'BATCH' ? '批量导出' : '单课导出'),
    },
    { title: '课次数', dataIndex: 'lessonIds', width: 90, render: (ids) => (ids?.length ? `${ids.length} 节` : '-') },
    {
      title: '状态',
      dataIndex: 'status',
      width: 100,
      render: (value) =>
        value === 'SUCCESS' ? <Tag color="green">已完成</Tag> : value === 'FAILED' ? <Tag color="red">失败</Tag> : <Tag>生成中</Tag>,
    },
    { title: '导出人', dataIndex: 'ownerName', width: 100, render: (v) => v || '-' },
    { title: '导出时间', dataIndex: 'createAt', width: 160, render: fmt },
    {
      title: '操作',
      key: 'actions',
      width: 100,
      render: (_, record) => (
        <Button
          type="link"
          size="small"
          icon={<DownloadOutlined />}
          disabled={record.status !== 'SUCCESS'}
          onClick={() => download(record)}
        >
          下载
        </Button>
      ),
    },
  ]

  return (
    <Space orientation="vertical" size={16} style={{ width: '100%' }}>
      <Card>
        <Space align="center" style={{ width: '100%', justifyContent: 'space-between' }}>
          <div>
            <Title level={4} style={{ margin: 0 }}>
              文档导出
            </Title>
            <Text type="secondary">按教学方案导出教师版 / 家长版文档，支持单课与整方案批量导出</Text>
          </div>
          <Button type="primary" icon={<FileTextOutlined />} loading={generating} onClick={generate}>
            生成并下载
          </Button>
        </Space>

        <Alert
          style={{ margin: '16px 0' }}
          type="info"
          showIcon
          message="文档内容由系统按课次与知识点卡片自动汇总，不调用 AI 生成；家长版只包含学习目标、核心知识点、题型与课后安排，不含题目、答案与授课策略。"
        />

        <Space direction="vertical" size={12} style={{ width: '100%' }}>
          <Space wrap>
            <span>教学方案：</span>
            <Select
              showSearch
              optionFilterProp="label"
              placeholder="选择已发布的教学方案"
              style={{ width: 320 }}
              value={planId}
              onChange={choosePlan}
              options={plans.map((item) => ({
                value: item.id,
                label: `${item.title}（${item.grade || '-'} ${item.subject || '-'}）`,
              }))}
            />
            <span>文档类型：</span>
            <Radio.Group
              value={docType}
              onChange={(e) => setDocType(e.target.value)}
              options={EXPORT_DOC_TYPES.map((item) => ({ value: item.value, label: item.label }))}
              optionType="button"
              buttonStyle="solid"
            />
          </Space>
          <Space align="start" style={{ width: '100%' }}>
            <span style={{ whiteSpace: 'nowrap', paddingTop: 4 }}>导出课次：</span>
            <Select
              mode="multiple"
              allowClear
              placeholder={planId ? '默认全选，可取消不需要的课次' : '请先选择教学方案'}
              style={{ width: '100%' }}
              value={lessonIds}
              onChange={setLessonIds}
              options={lessons.map((item) => ({
                value: item.id,
                label: `第 ${item.seq} 课时 · ${item.title}`,
              }))}
            />
          </Space>
        </Space>
      </Card>

      <Card title="导出记录">
        <Table
          rowKey="id"
          size="middle"
          loading={loading}
          dataSource={rows}
          columns={columns}
          pagination={{
            current,
            pageSize,
            total,
            onChange: (page, size) => {
              setCurrent(page)
              setPageSize(size)
            },
          }}
        />
      </Card>
    </Space>
  )
}
