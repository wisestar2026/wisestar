import { lazy, Suspense } from 'react'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { Spin } from 'antd'

const LoginPage = lazy(() => import('./pages/LoginPage'))
const MainLayout = lazy(() => import('./layouts/MainLayout'))
const DashboardPage = lazy(() => import('./pages/DashboardPage'))
const PlanListPage = lazy(() => import('./pages/PlanListPage'))
const KnowledgeGraphPage = lazy(() => import('./pages/KnowledgeGraphPage'))
const LessonListPage = lazy(() => import('./pages/LessonListPage'))
const LessonEditPage = lazy(() => import('./pages/LessonEditPage'))
const ExamListPage = lazy(() => import('./pages/ExamListPage'))
const ExamEditPage = lazy(() => import('./pages/ExamEditPage'))
const AnalysisPage = lazy(() => import('./pages/AnalysisPage'))
const PaperListPage = lazy(() => import('./pages/PaperListPage'))
const PaperEditPage = lazy(() => import('./pages/PaperEditPage'))
const PaperTemplatesPage = lazy(() => import('./pages/PaperTemplatesPage'))
const ResourceListPage = lazy(() => import('./pages/ResourceListPage'))
const ExportPage = lazy(() => import('./pages/ExportPage'))

const basename = (import.meta.env.BASE_URL || '/').replace(/\/$/, '') || '/'

const Loading = () => (
  <div className="page-loading">
    <Spin />
  </div>
)

export default function App() {
  return (
    <BrowserRouter basename={basename}>
      <Suspense fallback={<Loading />}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/" element={<MainLayout />}>
            <Route index element={<Navigate to="/dashboard" replace />} />
            <Route path="dashboard" element={<DashboardPage />} />
            <Route path="plans" element={<PlanListPage />} />
            <Route path="lessons" element={<LessonListPage />} />
            <Route path="lessons/:id" element={<LessonEditPage />} />
            <Route path="exams" element={<ExamListPage />} />
            <Route path="exams/:id" element={<ExamEditPage />} />
            <Route path="analysis" element={<AnalysisPage />} />
            <Route path="papers" element={<PaperListPage />} />
            <Route path="papers/new" element={<PaperEditPage />} />
            <Route path="papers/templates" element={<PaperTemplatesPage />} />
            <Route path="papers/:id" element={<PaperEditPage />} />
            <Route path="resources" element={<ResourceListPage />} />
            <Route path="export" element={<ExportPage />} />
            <Route path="graph" element={<KnowledgeGraphPage />} />
          </Route>
          <Route path="*" element={<Navigate to="/dashboard" replace />} />
        </Routes>
      </Suspense>
    </BrowserRouter>
  )
}
