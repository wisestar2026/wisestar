/**
 * 英语错题针对性组卷 API（后台管理端）。
 */
import request from './request';

/** 按学号/姓名搜索学员 */
export function searchEnglishPaperStudents(keyword) {
  return request.get('/english/paper/students', { params: { keyword: keyword || undefined } });
}

/** 按学员未消灭错题汇总可选题型与单元 */
export function getEnglishPaperStudentOptions(studentId) {
  return request.get('/english/paper/student-options', { params: { studentId } });
}

/** 按学员错题生成针对性试卷（可按题型/单元过滤，优先薄弱） */
export function generateEnglishWrongPaper(data) {
  return request.post('/english/paper/wrong', data);
}
