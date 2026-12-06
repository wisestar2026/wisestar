import { useCallback, useEffect, useState } from 'react'
import {
  Alert,
  App as AntApp,
  Button,
  Card,
  Form,
  Input,
  Modal,
  Select,
  Space,
  Table,
  Tag,
  Typography,
} from 'antd'
import { LinkOutlined, PlusOutlined, ReloadOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import { GRADES, RESOURCE_CATEGORIES, SUBJECTS } from '../constants'
import { createResource, deleteResource, fetchResources, updateResource } from '../api/resource'
import { useAuthStore } from '../store/auth'

const { Text, Title } = Typography

const fmt = (value) => (value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-')

export default function ResourceListPage() {
  const { message, modal } = AntApp.useApp()
  const user = useAuthStore((s) => s.user)
  const canAll = user?.role === 'ADMIN' || user?.role === 'SUPERVISOR'
  const [form] = Form.useForm()

  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [current, setCurrent] = useState(1)
  const [pageSize, setPageSize] = useState(20)
  const [loading, setLoading] = useState(false)
  const [filters, setFilters] = useState({})
  const [open, setOpen] = useState(false)
  const [saving, setSaving] = useState(false)
  const [editing, setEditing] = useState(null)

  const load = useCallback(async () => {
    setLoading(true)
    try {
      const data = await fetchResources({ current, pageSize, ...filters })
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

  const openCreate = () => {
    setEditing(null)
    form.resetFields()
    setOpen(true)
  }

  const openEdit = (record) => {
    setEditing(record)
    form.setFieldsValue({ ...record, kpRefs: (record.kpRefs || []).map((item) => item.name) })
    setOpen(true)
  }

  const save = async () => {
    try {
      const values = await form.validateFields()
      setSaving(true)
      const payload = {
        ...values,
        kpRefs: (values.kpRefs || []).map((name) => ({ id: name, name })),
      }
      if (editing) {
        await updateResource(editing.id, payload)
      } else {
        await createResource(payload)
      }
      setOpen(false)
      message.success('资源已保存')
      load()
    } catch (e) {
      if (e?.errorFields) return
      message.error(e.message)
    } finally {
      setSaving(false)
    }
  }

  const remove = (record) => {
    modal.confirm({
      title: '删除资源',
      content: `确认删除「${record.name}」？课次中的引用会同步移除。`,
      okText: '删除',
      okButtonProps: { danger: true },
      cancelText: '取消',
      onOk: async () => {
        try {
          await deleteResource(record.id)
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
      title: '资源名称',
      dataIndex: 'name',
      render: (value, record) => (
        <a href={record.url} target="_blank" rel="noreferrer">
          {value} <LinkOutlined />
        </a>
      ),
    },
    {
      title: '分类',
      dataIndex: 'category',
      width: 150,
      render: (value) => (value ? <Tag color="blue">{value}</Tag> : '-'),
    },
    { title: '学科', dataIndex: 'subject', width: 90, render: (v) => v || '-' },
    { title: '年级', dataIndex: 'grade', width: 100, render: (v) => v || '-' },
    { title: '简介', dataIndex: 'intro', ellipsis: true, render: (v) => v || '-' },
    { title: '知识点', dataIndex: 'kpRefs', width: 180, render: (refs) => (refs?.length ? refs.map((r) => r.name).join('、') : '-') },
    { title: '录入人', dataIndex: 'ownerName', width: 100, render: (v) => v || '-' },
    { title: '更新时间', dataIndex: 'updateAt', width: 160, render: fmt },
    {
      title: '操作',
      key: 'actions',
      width: 140,
      render: (_, record) => {
        const editable = canAll || record.createBy === user?.id
        return (
          <Space size={4}>
            <Button type="link" size="small" disabled={!editable} onClick={() => openEdit(record)}>
              编辑
            </Button>
            <Button type="link" size="small" danger disabled={!editable} onClick={() => remove(record)}>
              删除
            </Button>
          </Space>
        )
      },
    },
  ]

  return (
    <Card>
      <Space orientation="vertical" size={16} style={{ width: '100%' }}>
        <Space align="center" style={{ width: '100%', justifyContent: 'space-between' }}>
          <div>
            <Title level={4} style={{ margin: 0 }}>
              资源导航
            </Title>
            <Text type="secondary">汇集官方平台、试卷站点、课文素材等外部资源，供备课与组卷参考</Text>
          </div>
          <Space>
            <Button icon={<ReloadOutlined />} onClick={load}>
              刷新
            </Button>
            <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>
              新增资源
            </Button>
          </Space>
        </Space>

        <Alert
          type="warning"
          showIcon
          message="外部资源由老师自行录入，内容与可用性请自行甄别；请勿录入需要付费或存在版权风险的未授权资源。"
        />

        <Space wrap>
          <Select
            allowClear
            placeholder="分类"
            style={{ width: 170 }}
            options={RESOURCE_CATEGORIES.map((item) => ({ value: item, label: item }))}
            onChange={(value) => {
              setCurrent(1)
              setFilters((prev) => ({ ...prev, category: value }))
            }}
          />
          <Select
            allowClear
            placeholder="学科"
            style={{ width: 120 }}
            options={SUBJECTS.map((item) => ({ value: item, label: item }))}
            onChange={(value) => {
              setCurrent(1)
              setFilters((prev) => ({ ...prev, subject: value }))
            }}
          />
          <Select
            allowClear
            placeholder="年级"
            style={{ width: 120 }}
            options={GRADES.map((item) => ({ value: item, label: item }))}
            onChange={(value) => {
              setCurrent(1)
              setFilters((prev) => ({ ...prev, grade: value }))
            }}
          />
          <Input.Search
            allowClear
            placeholder="搜索名称 / 简介"
            style={{ width: 240 }}
            onSearch={(value) => {
              setCurrent(1)
              setFilters((prev) => ({ ...prev, keyword: value || undefined }))
            }}
          />
        </Space>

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
            showSizeChanger: true,
            onChange: (page, size) => {
              setCurrent(page)
              setPageSize(size)
            },
          }}
        />
      </Space>

      <Modal
        title={editing ? '编辑资源' : '新增资源'}
        open={open}
        onCancel={() => setOpen(false)}
        onOk={save}
        confirmLoading={saving}
        okText="保存"
        width={640}
        destroyOnHidden
      >
        <Form form={form} layout="vertical">
          <Form.Item name="name" label="资源名称" rules={[{ required: true, message: '请填写资源名称' }]}>
            <Input maxLength={200} placeholder="如：国家中小学智慧教育平台" />
          </Form.Item>
          <Form.Item
            name="url"
            label="资源链接"
            rules={[
              { required: true, message: '请填写资源链接' },
              { pattern: /^https?:\/\//i, message: '链接需以 http:// 或 https:// 开头' },
            ]}
          >
            <Input maxLength={500} placeholder="https://" />
          </Form.Item>
          <Space.Compact block>
            <Form.Item name="category" label="分类" style={{ flex: 1, marginRight: 8 }}>
              <Select allowClear options={RESOURCE_CATEGORIES.map((item) => ({ value: item, label: item }))} />
            </Form.Item>
            <Form.Item name="subject" label="学科" style={{ flex: 1, marginRight: 8 }}>
              <Select allowClear options={SUBJECTS.map((item) => ({ value: item, label: item }))} />
            </Form.Item>
            <Form.Item name="grade" label="年级" style={{ flex: 1 }}>
              <Select allowClear options={GRADES.map((item) => ({ value: item, label: item }))} />
            </Form.Item>
          </Space.Compact>
          <Form.Item name="intro" label="资源简介">
            <Input.TextArea rows={3} maxLength={1000} showCount placeholder="适合的年级、使用方式、注意事项" />
          </Form.Item>
          <Form.Item name="kpRefs" label="关联知识点（输入后回车添加）">
            <Select mode="tags" open={false} placeholder="如：一元一次方程、光的反射" />
          </Form.Item>
        </Form>
      </Modal>
    </Card>
  )
}
