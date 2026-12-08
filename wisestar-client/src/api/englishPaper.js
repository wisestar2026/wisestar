/**
 * 英语错题针对性组卷 API（后台管理端）。
 */
import request from './request';

/** 按学号/姓名搜索学员 */
export function searchEnglishPaperStudents(keyword) {
  return request.get('/english/paper/students', { params: { keyword: keyword || undefined } });
}

/** 按学员错题生成针对性试卷 */
export function generateEnglishWrongPaper(data) {
  return request.post('/english/paper/wrong', data);
}
