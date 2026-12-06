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
import { PlusOutlined, ReloadOutlined, SaveOutlined, SnippetsOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import { GRADES, SUBJECTS } from '../constants'
import { deletePaper, fetchPapers, savePaperTemplate } from '../api/paper'

const { Text, Title } = Typography

const fmt = (value) => (value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-')

export default function PaperListPage() {
  const navigate = useNavigate()
  const { message, modal } = AntApp.useApp()
  const [templateForm] = Form.useForm()

  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [current, setCurrent] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [loading, setLoading] = useState(false)
  const [filters, setFilters] = useState({})
  const [templateOpen, setTemplateOpen] = useState(false)
  const [templateTarget, setTemplateTarget] = useState(null)

  const load = useCallback(async () => {
    setLoading(true)
    try {
      const data = await fetchPapers({ current, pageSize, ...filters })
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

  const openTemplate = (record) => {
    setTemplateTarget(record)
    templateForm.setFieldsValue({ templateName: `${record.name} 模板` })
    setTemplateOpen(true)
  }

  const saveTemplate = async () => {
    try {
      const values = await templateForm.validateFields()
      await savePaperTemplate(templateTarget.id, values.templateName)
      message.success('已保存为模板')
      setTemplateOpen(false)
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    }
  }

  const remove = (record) => {
    modal.confirm({
      title: '删除试卷',
      content: `确认删除「${record.name}」？`,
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
    { title: '试卷名称', dataIndex: 'name', ellipsis: true },
    { title: '年级', dataIndex: 'grade', width: 100 },
    { title: '学科', dataIndex: 'subject', width: 90 },
    { title: '题数', dataIndex: 'questionCount', width: 80 },
    { title: '满分', dataIndex: 'totalScore', width: 80 },
    { title: '时长', dataIndex: 'duration', width: 90, render: (v) => (v ? `${v} 分钟` : '-') },
    { title: '更新时间', dataIndex: 'updateAt', width: 160, render: fmt },
    {
      title: '操作',
      key: 'actions',
      width: 240,
      render: (_, record) => (
        <Space size={4} wrap>
          <Button type="link" size="small" onClick={() => navigate(`/papers/${record.id}`)}>
            编辑
          </Button>
          <Button type="link" size="small" icon={<SaveOutlined />} onClick={() => openTemplate(record)}>
            存模板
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
              组卷中心
            </Title>
            <Text type="secondary">支持从已归档真题选题、手动补题，学生卷/教师卷双视图，保存即定稿</Text>
          </div>
          <Space>
            <Button icon={<SnippetsOutlined />} onClick={() => navigate('/papers/templates')}>
              我的模板
            </Button>
            <Button type="primary" icon={<PlusOutlined />} onClick={() => navigate('/papers/new')}>
              新建试卷
            </Button>
          </Space>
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
            placeholder="按试卷名称搜索"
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
            showTotal: (t) => `共 ${t} 份试卷`,
            onChange: (page, size) => {
              setCurrent(page)
              setPageSize(size)
            },
          }}
        />
      </Space>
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
