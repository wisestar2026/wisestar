import { useCallback, useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  App as AntApp,
  Button,
  Card,
  Form,
  Input,
  Modal,
  Select,
  Space,
  Table,
  Typography,
} from 'antd'
import { ArrowLeftOutlined, PlusOutlined, ReloadOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import { GRADES, SUBJECTS } from '../constants'
import { createPaperFromTemplate, deletePaper, fetchTemplates } from '../api/paper'

const { Text, Title } = Typography

const fmt = (value) => (value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-')

export default function PaperTemplatesPage() {
  const navigate = useNavigate()
  const { message, modal } = AntApp.useApp()
  const [useForm] = Form.useForm()

  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [current, setCurrent] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [loading, setLoading] = useState(false)
  const [filters, setFilters] = useState({})
  const [useOpen, setUseOpen] = useState(false)
  const [useTarget, setUseTarget] = useState(null)

  const load = useCallback(async () => {
    setLoading(true)
    try {
      const data = await fetchTemplates({ current, pageSize, ...filters })
      setRows(data.list)
      setTotal(data.total)
    } catch (e) {
      message.error(e.message)
    } finally {
      setLoading(false)
    }
  }, [current, pageSize, filters, message])

  useEffect(() => {
    load()
  }, [load])

  const openUse = (record) => {
    setUseTarget(record)
    useForm.setFieldsValue({
      name: `${record.templateName || record.name} 副本`,
      grade: record.grade,
      subject: record.subject,
      duration: record.duration,
    })
    setUseOpen(true)
  }

  const useTemplate = async () => {
    try {
      const values = await useForm.validateFields()
      const data = await createPaperFromTemplate(useTarget.id, values)
      message.success('已按模板生成试卷')
      setUseOpen(false)
      navigate(`/papers/${data.paper.id}`)
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    }
  }

  const remove = (record) => {
    modal.confirm({
      title: '删除模板',
      content: `确认删除模板「${record.templateName || record.name}」？`,
      okText: '删除',
      okButtonProps: { danger: true },
      cancelText: '取消',
      onOk: async () => {
        try {
          await deletePaper(record.id)
          message.success('已删除')
          load()
        } catch (e) {
          message.error(e.message)
        }
      },
    })
  }

  const columns = [
    {
      title: '模板名称',
      dataIndex: 'templateName',
      ellipsis: true,
      render: (value, record) => value || record.name,
    },
    { title: '年级', dataIndex: 'grade', width: 100 },
    { title: '学科', dataIndex: 'subject', width: 90 },
    { title: '题数', dataIndex: 'questionCount', width: 80 },
    { title: '满分', dataIndex: 'totalScore', width: 80 },
    { title: '时长', dataIndex: 'duration', width: 90, render: (v) => (v ? `${v} 分钟` : '-') },
    { title: '更新时间', dataIndex: 'updateAt', width: 160, render: fmt },
    {
      title: '操作',
      key: 'actions',
      width: 220,
      render: (_, record) => (
        <Space size={4} wrap>
          <Button type="link" size="small" icon={<PlusOutlined />} onClick={() => openUse(record)}>
            使用模板
          </Button>
          <Button type="link" size="small" onClick={() => navigate(`/papers/${record.id}`)}>
            编辑
          </Button>
          <Button type="link" size="small" danger onClick={() => remove(record)}>
            删除
          </Button>
        </Space>
      ),
    },
  ]

  return (
    <Card>
      <Space orientation="vertical" size={16} style={{ width: '100%' }}>
        <Space align="center" style={{ width: '100%', justifyContent: 'space-between' }}>
          <div>
            <Title level={4} style={{ margin: 0 }}>
              我的模板
            </Title>
            <Text type="secondary">模板仅记录题目顺序与分值结构，使用模板会复制一份新试卷</Text>
          </div>
          <Button icon={<ArrowLeftOutlined />} onClick={() => navigate('/papers')}>
            返回组卷中心
          </Button>
        </Space>
        <Space wrap>
          <Select
            allowClear
            placeholder="年级"
            style={{ width: 120 }}
            options={GRADES.map((g) => ({ value: g, label: g }))}
            onChange={(value) => {
              setCurrent(1)
              setFilters((prev) => ({ ...prev, grade: value }))
            }}
          />
          <Select
            allowClear
            placeholder="学科"
            style={{ width: 120 }}
            options={SUBJECTS.map((s) => ({ value: s, label: s }))}
            onChange={(value) => {
              setCurrent(1)
              setFilters((prev) => ({ ...prev, subject: value }))
            }}
          />
          <Input.Search
            allowClear
            placeholder="按模板名称搜索"
            style={{ width: 240 }}
            onSearch={(value) => {
              setCurrent(1)
              setFilters((prev) => ({ ...prev, keyword: value || undefined }))
            }}
          />
          <Button icon={<ReloadOutlined />} onClick={() => load()}>
            刷新
          </Button>
        </Space>
        <Table
          rowKey="id"
          size="middle"
          loading={loading}
          columns={columns}
          dataSource={rows}
          pagination={{
            current,
            pageSize,
            total,
            showSizeChanger: true,
            showTotal: (t) => `共 ${t} 个模板`,
            onChange: (page, size) => {
              setCurrent(page)
              setPageSize(size)
            },
          }}
        />
      </Space>
      <Modal
        open={useOpen}
        title="使用模板创建试卷"
        okText="创建"
        cancelText="取消"
        onCancel={() => setUseOpen(false)}
        onOk={useTemplate}
      >
        <Form form={useForm} layout="vertical">
          <Form.Item name="name" label="试卷名称" rules={[{ required: true, message: '请输入试卷名称' }]}>
            <Input />
          </Form.Item>
          <Space size={12} style={{ width: '100%' }}>
            <Form.Item name="grade" label="年级" style={{ flex: 1 }}>
              <Select allowClear options={GRADES.map((g) => ({ value: g, label: g }))} />
            </Form.Item>
            <Form.Item name="subject" label="学科" style={{ flex: 1 }}>
              <Select allowClear options={SUBJECTS.map((s) => ({ value: s, label: s }))} />
            </Form.Item>
          </Space>
          <Form.Item name="duration" label="时长（分钟）">
            <Input type="number" min={0} />
          </Form.Item>
        </Form>
      </Modal>
    </Card>
  )
}
