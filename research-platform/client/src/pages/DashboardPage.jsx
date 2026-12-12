import { useCallback, useEffect, useState } from 'react'
import {
  App as AntApp,
  Badge,
  Button,
  Card,
  Col,
  Descriptions,
  Drawer,
  Empty,
  Row,
  Space,
  Spin,
  Statistic,
  Tag,
  Typography,
} from 'antd'
import {
  BookOutlined,
  CheckCircleOutlined,
  ReadOutlined,
  ReloadOutlined,
  RightOutlined,
  TeamOutlined,
} from '@ant-design/icons'
import { SEMESTERS } from '../constants'
import { fetchDashboardOverview } from '../api/dashboard'

const { Title, Text, Paragraph } = Typography

const semesterLabel = (value) => SEMESTERS.find((item) => item.value === value)?.label || value || '-'

const STATUS_COLOR = { APPROVED: 'green', PENDING: 'gold', DRAFT: 'default', REJECTED: 'red' }
const LESSON_COLOR = { FINAL: 'green', PENDING: 'gold', DRAFT: 'default' }

export default function DashboardPage() {
  const { message } = AntApp.useApp()
  const [overview, setOverview] = useState(null)
  const [loading, setLoading] = useState(false)
  const [active, setActive] = useState(null)

  const load = useCallback(async () => {
    setLoading(true)
    try {
      setOverview(await fetchDashboardOverview())
    } catch (e) {
      message.error(e.message)
    } finally {
      setLoading(false)
    }
  }, [message])

  useEffect(() => {
    load()
  }, [load])

  const subjects = overview?.subjects || []

  return (
    <div className="dash-page">
      <div className="dash-hero">
        <div>
          <Title level={4} className="dash-hero-title">教学仪表盘</Title>
          <Text type="secondary">按学科查看班级课程分布，点击课程可查看课次安排与内容概览。</Text>
        </div>
        <Button icon={<ReloadOutlined />} onClick={load} loading={loading}>刷新</Button>
      </div>

      <Row gutter={[16, 16]} className="dash-stats">
        <Col xs={12} lg={6}>
          <Card variant="borderless">
            <Statistic title="学科数" value={overview?.subjectCount ?? 0} prefix={<ReadOutlined />} />
          </Card>
        </Col>
        <Col xs={12} lg={6}>
          <Card variant="borderless">
            <Statistic title="课程数（班级）" value={overview?.courseCount ?? 0} prefix={<TeamOutlined />} />
          </Card>
        </Col>
        <Col xs={12} lg={6}>
          <Card variant="borderless">
            <Statistic title="课次总数" value={overview?.lessonCount ?? 0} prefix={<BookOutlined />} />
          </Card>
        </Col>
        <Col xs={12} lg={6}>
          <Card variant="borderless">
            <Statistic title="已发布课程" value={overview?.publishedCourseCount ?? 0} prefix={<CheckCircleOutlined />} />
          </Card>
        </Col>
      </Row>

      <Spin spinning={loading}>
        {subjects.length === 0 ? (
          <Card variant="borderless">
            <Empty description="暂无课程数据，请先在「班课方案」中创建班级课程" />
          </Card>
        ) : (
          <div className="dash-subjects">
            {subjects.map((group) => (
              <Card
                key={group.subject}
                variant="borderless"
                className="dash-subject"
                title={<span className="dash-subject-title">{group.subject}</span>}
                extra={
                  <Space size={8} wrap>
                    <Tag color="blue">{group.courseCount} 门课程</Tag>
                    <Tag>{group.lessonCount} 个课次</Tag>
                  </Space>
                }
              >
                <div className="dash-course-grid">
                  {group.courses.map((course) => (
                    <div
                      key={course.id}
                      className="dash-course"
                      onClick={() => setActive({ subject: group.subject, course })}
                    >
                      <div className="dash-course-head">
                        <Text strong className="dash-course-title">{course.title}</Text>
                        <Tag color={STATUS_COLOR[course.status]}>{course.statusName}</Tag>
                      </div>
                      <div className="dash-course-meta">
                        <span>{course.grade}</span>
                        <span>{course.classType}</span>
                        <span>{semesterLabel(course.semester)}</span>
                      </div>
                      <div className="dash-course-foot">
                        <Badge color="#1668dc" text={`${course.lessonCount} 个课次`} />
                        <span className="dash-course-hours">{course.classHours} 课时</span>
                        <RightOutlined className="dash-course-arrow" />
                      </div>
                    </div>
                  ))}
                </div>
              </Card>
            ))}
          </div>
        )}
      </Spin>

      <Drawer
        open={!!active}
        onClose={() => setActive(null)}
        size="large"
        title={active?.course?.title}
        extra={active?.course && <Tag color={STATUS_COLOR[active.course.status]}>{active.course.statusName}</Tag>}
      >
        {active?.course && <CourseDetail subject={active.subject} course={active.course} />}
      </Drawer>
    </div>
  )
}

function CourseDetail({ subject, course }) {
  return (
    <div className="dash-detail">
      <Descriptions column={2} size="small" bordered>
        <Descriptions.Item label="学科">{subject}</Descriptions.Item>
        <Descriptions.Item label="年级">{course.grade}</Descriptions.Item>
        <Descriptions.Item label="班型">{course.classType}</Descriptions.Item>
        <Descriptions.Item label="学期">{semesterLabel(course.semester)}</Descriptions.Item>
        <Descriptions.Item label="总课时">{course.classHours} 课时</Descriptions.Item>
        <Descriptions.Item label="课次数量">{course.lessonCount} 个</Descriptions.Item>
        <Descriptions.Item label="创建人">{course.ownerName || '-'}</Descriptions.Item>
        <Descriptions.Item label="状态">{course.statusName}</Descriptions.Item>
      </Descriptions>

      {course.goal && (
        <section className="dash-detail-block">
          <Text strong>教学目标</Text>
          <Paragraph className="dash-detail-text">{course.goal}</Paragraph>
        </section>
      )}
      {course.outline && (
        <section className="dash-detail-block">
          <Text strong>方案纲要</Text>
          <Paragraph className="dash-detail-text">{course.outline}</Paragraph>
        </section>
      )}

      <section className="dash-detail-block">
        <Text strong>课次安排（{course.lessonCount}）</Text>
        {course.lessons.length === 0 ? (
          <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="该课程下还没有课次" />
        ) : (
          <div className="dash-lessons">
            {course.lessons.map((lesson) => (
              <div key={`${lesson.seq}-${lesson.title}`} className="dash-lesson">
                <div className="dash-lesson-head">
                  <span className="dash-lesson-seq">第 {lesson.seq} 讲</span>
                  <Text strong className="dash-lesson-title">{lesson.title}</Text>
                  <Tag color={LESSON_COLOR[lesson.status]}>{lesson.statusName}</Tag>
                </div>
                <Paragraph className="dash-lesson-summary" type="secondary" ellipsis={{ rows: 3 }}>
                  {lesson.summary || '暂无内容说明'}
                </Paragraph>
                {lesson.subjectRef && (
                  <Text type="secondary" className="dash-lesson-ref">知识点：{lesson.subjectRef}</Text>
                )}
              </div>
            ))}
          </div>
        )}
      </section>
    </div>
  )
}
