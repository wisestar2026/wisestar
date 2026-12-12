import { Layout, Menu, Space, Tag, Typography, Button } from 'antd'
import {
  ApartmentOutlined,
  BarChartOutlined,
  BookOutlined,
  DashboardOutlined,
  DownloadOutlined,
  FileTextOutlined,
  FormOutlined,
  LinkOutlined,
  LogoutOutlined,
  ReadOutlined,
  SolutionOutlined,
} from '@ant-design/icons'
import { Navigate, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useAuthStore } from '../store/auth'

const { Header, Sider, Content } = Layout

const MENU_ITEMS = [
  { key: '/dashboard', icon: <DashboardOutlined />, label: '教学仪表盘' },
  { key: '/plans', icon: <FileTextOutlined />, label: '班课方案' },
  { key: '/lessons', icon: <BookOutlined />, label: '课次备课' },
  { key: '/exams', icon: <SolutionOutlined />, label: '真题库' },
  { key: '/analysis', icon: <BarChartOutlined />, label: '考点分析' },
  { key: '/papers', icon: <FormOutlined />, label: '组卷中心' },
  { key: '/resources', icon: <LinkOutlined />, label: '资源导航' },
  { key: '/export', icon: <DownloadOutlined />, label: '文档导出' },
  { key: '/graph', icon: <ApartmentOutlined />, label: '知识图谱' },
]

function resolveKey(pathname) {
  const hit = MENU_ITEMS.find((item) => pathname === item.key || pathname.startsWith(`${item.key}/`))
  return hit ? hit.key : '/dashboard'
}

export default function MainLayout() {
  const navigate = useNavigate()
  const location = useLocation()
  const user = useAuthStore((s) => s.user)
  const logout = useAuthStore((s) => s.logout)

  if (!localStorage.getItem('research-token')) {
    return <Navigate to="/login" replace />
  }

  const roleName = { ADMIN: '系统管理员', SUPERVISOR: '教学主管', TEACHER: '任课老师' }[user?.role] || '教研用户'
  const selectedKey = resolveKey(location.pathname)
  const current = MENU_ITEMS.find((item) => item.key === selectedKey)

  return (
    <Layout className="app-shell">
      <Sider
        className="app-sider"
        width={224}
        theme="light"
        breakpoint="lg"
        collapsedWidth={0}
        collapsible
      >
        <div className="app-brand">
          <ReadOutlined className="app-logo" />
          <div className="app-brand-text">
            <span className="app-brand-title">智慧星教研平台</span>
            <span className="app-brand-sub">教学研究 · 备课协同</span>
          </div>
        </div>
        <Menu
          mode="inline"
          selectedKeys={[selectedKey]}
          className="app-menu-vertical"
          items={MENU_ITEMS}
          onClick={({ key }) => navigate(key)}
        />
      </Sider>
      <Layout className="app-main">
        <Header className="app-header">
          <Typography.Text className="app-header-title">{current?.label}</Typography.Text>
          <span className="spacer" />
          <Space size={8}>
            <Typography.Text>{user?.name}</Typography.Text>
            <Tag color="blue">{roleName}</Tag>
            <Button
              type="text"
              icon={<LogoutOutlined />}
              onClick={async () => {
                await logout()
                navigate('/login', { replace: true })
              }}
            >
              退出
            </Button>
          </Space>
        </Header>
        <Content className="app-content">
          <Outlet />
        </Content>
      </Layout>
    </Layout>
  )
}
