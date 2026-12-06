import { useCallback, useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Alert, Button, Card, Select, Space, Table, Tabs, Tag, Typography } from 'antd'
import { GRADES, SEMESTERS, SUBJECTS } from '../constants'
import { fetchExams } from '../api/exam'
import { fetchPlans } from '../api/plan'
import {
  fetchKeyQuestions,
  fetchKnowledgeAnalysis,
  fetchLessonMatches,
  fetchTypeAnalysis,
} from '../api/analysis'

const { Text } = Typography

export default function AnalysisPage() {
  const navigate = useNavigate()
  const [filters, setFilters] = useState({ semester: undefined, grade: undefined, subject: undefined })
  const [paperIds, setPaperIds] = useState([])
  const [archived, setArchived] = useState([])

  const [knowledge, setKnowledge] = useState([])
  const [types, setTypes] = useState([])
  const [keys, setKeys] = useState([])
  const [loading, setLoading] = useState(false)

  const [plans, setPlans] = useState([])
  const [matchPaperId, setMatchPaperId] = useState()
  const [matchPlanId, setMatchPlanId] = useState()
  const [matches, setMatches] = useState([])
  const [matchLoading, setMatchLoading] = useState(false)

  useEffect(() => {
    fetchExams({ current: 1, pageSize: 100, status: 'ARCHIVED' })
      .then((result) => setArchived(result.list || []))
      .catch(() => setArchived([]))
    fetchPlans({ current: 1, pageSize: 100, status: 'APPROVED' })
      .then((result) => setPlans(result.list || []))
      .catch(() => setPlans([]))
  }, [])

  const load = useCallback(async () => {
    setLoading(true)
    const params = { ...filters, paperIds: paperIds.length ? paperIds.join(',') : undefined }
    try {
      const [k, t, q] = await Promise.all([
        fetchKnowledgeAnalysis(params),
        fetchTypeAnalysis(params),
        fetchKeyQuestions(params),
      ])
      setKnowledge(k || [])
      setTypes(t || [])
      setKeys(q || [])
    } catch {
      setKnowledge([])
      setTypes([])
      setKeys([])
    } finally {
      setLoading(false)
    }
  }, [filters, paperIds])

  useEffect(() => {
    load()
  }, [load])

  const loadMatches = async () => {
    if (!matchPaperId || !matchPlanId) return
    setMatchLoading(true)
    try {
      setMatches(await fetchLessonMatches({ paperId: matchPaperId, planId: matchPlanId }))
    } catch {
      setMatches([])
    } finally {
      setMatchLoading(false)
    }
  }

  const knowledgeColumns = [
    { title: '#', width: 60, render: (_, __, index) => index + 1 },
    { title: '知识点', dataIndex: 'knowledgeName' },
    { title: '考查次数', dataIndex: 'count', width: 110, sorter: (a, b) => a.count - b.count },
    {
      title: '累计分值',
      dataIndex: 'totalScore',
      width: 110,
      sorter: (a, b) => a.totalScore - b.totalScore,
      render: (v) => `${v} 分`,
    },
    {
      title: '分值占比',
      dataIndex: 'ratio',
      width: 110,
      render: (v) => `${v}%`,
    },
  ]

  const typeColumns = [
    { title: '题型', dataIndex: 'type' },
    { title: '考查数量', dataIndex: 'count', width: 120, sorter: (a, b) => a.count - b.count },
    {
      title: '累计分值',
      dataIndex: 'totalScore',
      width: 120,
      sorter: (a, b) => a.totalScore - b.totalScore,
      render: (v) => `${v} 分`,
    },
  ]

  const keyColumns = [
    { title: '试卷', dataIndex: 'paperName' },
    { title: '题号', dataIndex: 'no', width: 80 },
    { title: '题型', dataIndex: 'type', width: 110 },
    { title: '分值', dataIndex: 'score', width: 80, render: (v) => `${v} 分` },
    {
      title: '关联知识点',
      dataIndex: 'kpNames',
      render: (names) =>
        names && names.length ? (
          <Space size={4} wrap>
            {names.map((n) => <Tag key={n}>{n}</Tag>)}
          </Space>
        ) : (
          <Text type="secondary">未关联</Text>
        ),
    },
  ]

  const matchColumns = [
    { title: '序号', dataIndex: 'seq', width: 70 },
    { title: '课次', dataIndex: 'title' },
    {
      title: '命中知识点',
      dataIndex: 'matchedKps',
      render: (names) => (
        <Space size={4} wrap>
          {(names || []).map((n) => <Tag key={n} color="blue">{n}</Tag>)}
        </Space>
      ),
    },
    { title: '命中数', dataIndex: 'matchCount', width: 90 },
  ]

  return (
    <Card variant="borderless">
      <div className="plan-toolbar">
        <Select
          allowClear
          placeholder="学期"
          style={{ width: 220 }}
          value={filters.semester}
          onChange={(v) => setFilters((p) => ({ ...p, semester: v }))}
          options={SEMESTERS}
        />
        <Select
          allowClear
          placeholder="年级"
          style={{ width: 120 }}
          value={filters.grade}
          onChange={(v) => setFilters((p) => ({ ...p, grade: v }))}
          options={GRADES.map((g) => ({ value: g, label: g }))}
        />
        <Select
          allowClear
          placeholder="学科"
          style={{ width: 110 }}
          value={filters.subject}
          onChange={(v) => setFilters((p) => ({ ...p, subject: v }))}
          options={SUBJECTS.map((s) => ({ value: s, label: s }))}
        />
        <Select
          mode="multiple"
          allowClear
          placeholder="限定试卷（可选）"
          style={{ minWidth: 280, flex: 1 }}
          value={paperIds}
          onChange={setPaperIds}
          options={archived.map((p) => ({ value: p.id, label: p.name }))}
          maxTagCount="responsive"
          optionFilterProp="label"
        />
      </div>

      <Alert
        style={{ marginBottom: 12 }}
        type="info"
        showIcon
        message="仅统计「已归档」真题；知识点占比 = 该知识点累计分值 / 本次范围内全部题目分值。"
      />

      <Space style={{ marginBottom: 12 }}>
        <Button
          type="primary"
          onClick={() => {
            const params = new URLSearchParams()
            if (filters.semester) params.set('semester', filters.semester)
            if (filters.grade) params.set('grade', filters.grade)
            if (filters.subject) params.set('subject', filters.subject)
            navigate(`/papers/new?${params.toString()}`)
          }}
        >
          按当前范围去组卷
        </Button>
        <Text type="secondary">携带学期、年级、学科进入组卷工作台</Text>
      </Space>

      <Tabs
        items={[
          {
            key: 'knowledge',
            label: '知识点统计',
            children: (
              <Table
                rowKey="knowledgeId"
                size="middle"
                loading={loading}
                dataSource={knowledge}
                columns={knowledgeColumns}
                pagination={false}
                locale={{ emptyText: '暂无数据，请先归档带知识点引用的真题' }}
              />
            ),
          },
          {
            key: 'types',
            label: '题型统计',
            children: (
              <Table
                rowKey="type"
                size="middle"
                loading={loading}
                dataSource={types}
                columns={typeColumns}
                pagination={false}
                locale={{ emptyText: '暂无数据' }}
              />
            ),
          },
          {
            key: 'keys',
            label: '重点题汇总',
            children: (
              <Table
                rowKey={(record) => `${record.paperId}-${record.no}`}
                size="middle"
                loading={loading}
                dataSource={keys}
                columns={keyColumns}
                pagination={false}
                locale={{ emptyText: '暂无重点题' }}
              />
            ),
          },
          {
            key: 'matches',
            label: '匹配课次',
            children: (
              <Space orientation="vertical" size={12} style={{ width: '100%' }}>
                <Space wrap>
                  <Select
                    placeholder="选择已归档真题"
                    style={{ width: 300 }}
                    value={matchPaperId}
                    onChange={setMatchPaperId}
                    options={archived.map((p) => ({ value: p.id, label: p.name }))}
                    optionFilterProp="label"
                    showSearch
                  />
                  <Select
                    placeholder="选择已发布方案"
                    style={{ width: 300 }}
                    value={matchPlanId}
                    onChange={setMatchPlanId}
                    options={plans.map((p) => ({ value: p.id, label: `${p.title}（${p.subject} · ${p.grade}）` }))}
                  />
                  <Tag color="blue" style={{ cursor: 'pointer' }} onClick={loadMatches}>匹配</Tag>
                </Space>
                <Text type="secondary" style={{ fontSize: 12 }}>
                  按真题知识点名称与课次/卡片内容做名称匹配，仅作推荐，最终绑定由人工确认。
                </Text>
                <Table
                  rowKey="lessonId"
                  size="middle"
                  loading={matchLoading}
                  dataSource={matches}
                  columns={matchColumns}
                  pagination={false}
                  locale={{ emptyText: '选择真题与方案后点击「匹配」' }}
                />
              </Space>
            ),
          },
        ]}
      />
    </Card>
  )
}
