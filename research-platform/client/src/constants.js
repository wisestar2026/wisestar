export const SEMESTERS = [
  { value: '2026-2027-1', label: '2026-2027 学年第一学期' },
  { value: '2026-2027-2', label: '2026-2027 学年第二学期' },
  { value: '2027-2028-1', label: '2027-2028 学年第一学期' },
]

export const SUBJECTS = ['语文', '数学', '英语', '物理', '化学', '生物']

export const GRADES = ['七年级', '八年级', '九年级', '高一', '高二', '高三']

export const CLASS_TYPES = ['同步班', '提高班', '冲刺班', '一对一']

export const PLAN_STATUS = [
  { value: 'DRAFT', label: '草稿', color: 'default' },
  { value: 'PENDING', label: '待审核', color: 'gold' },
  { value: 'APPROVED', label: '已发布', color: 'green' },
  { value: 'REJECTED', label: '已驳回', color: 'red' },
]

export const statusMeta = (value) => PLAN_STATUS.find((item) => item.value === value) || PLAN_STATUS[0]

export const LESSON_STATUS = [
  { value: 'DRAFT', label: '草稿', color: 'default' },
  { value: 'PENDING', label: '待审核', color: 'gold' },
  { value: 'FINAL', label: '已定稿', color: 'green' },
]

export const lessonStatusMeta = (value) => LESSON_STATUS.find((item) => item.value === value) || LESSON_STATUS[0]

export const EXAM_STATUS = [
  { value: 'DRAFT', label: '草稿', color: 'default' },
  { value: 'PENDING', label: '待审核', color: 'gold' },
  { value: 'ARCHIVED', label: '已归档', color: 'green' },
]

export const examStatusMeta = (value) => EXAM_STATUS.find((item) => item.value === value) || EXAM_STATUS[0]

export const EXAM_TYPES = ['期中', '期末', '月考', '联考', '模拟', '其他']

export const QUESTION_TYPES = ['单项选择', '多项选择', '填空', '判断', '解答', '作文', '其他']

export const DIFFICULTY_OPTIONS = [
  { value: '容易', label: '容易' },
  { value: '中等', label: '中等' },
  { value: '困难', label: '困难' },
]

export const PAPER_VIEWS = [
  { value: 'STUDENT', label: '学生卷' },
  { value: 'TEACHER', label: '教师卷' },
]

export const RESOURCE_CATEGORIES = [
  '国家官方教育平台',
  '试卷资源站点',
  '课文素材',
  '习题参考',
  '课件站点',
  '拓展阅读',
  '其他资源',
]

export const EXPORT_DOC_TYPES = [
  { value: 'TEACHER', label: '教师版', color: 'blue' },
  { value: 'PARENT', label: '家长版', color: 'green' },
]

export const exportDocTypeMeta = (value) =>
  EXPORT_DOC_TYPES.find((item) => item.value === value) || EXPORT_DOC_TYPES[0]
