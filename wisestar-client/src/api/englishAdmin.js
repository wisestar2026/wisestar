/**
 * englishAdmin.js - 英语后台内容管理 API（小节 / 语法）
 *
 * 说明:
 *   英语后台页面历史上多用原生 fetch + 硬编码 API_BASE；本文件集中封装
 *   本轮新增的「小节目录」「语法库」接口，统一走 axios 实例（自动解包
 *   { code, data, message }，并携带 sk-token 登录态）。
 *
 * 后端接口（EnglishSectionApi / EnglishGrammarApi，前缀 /api）:
 *   GET  /english/section/list   → 小节分页列表（version/grade/term/unit/section）
 *   POST /english/section/save   → 新增/更新小节
 *   POST /english/section/delete → 删除小节
 *   GET  /english/grammar/list   → 语法分页列表（version/grade/term/unit/section/title）
 *   POST /english/grammar/save   → 新增/更新语法
 *   POST /english/grammar/delete → 删除语法
 *   POST /english/grammar/ai-enrich → AI 批量补齐单元语法点（仅预览）
 *
 * 调用方:
 *   - pages/english/SectionManagePage.jsx
 *   - pages/english/GrammarManagePage.jsx
 *   - pages/english/WordManagePage.jsx / SentenceManagePage.jsx（小节候选下拉）
 */

import request from './request';
import axios from 'axios';

/** 单元目录（教研平台英语知识树）：按版本/年级/册别取，含单词数与句子数 */
export function getUnitBooks(params) {
  return request.get('/english/unit/books', { params });
}

/** 单元单词列表（教研平台只读浏览，走登录可读接口） */
export function getUnitWords(params) {
  return request.get('/english/word/list', { params });
}

/** 单元重点句子列表（教研平台只读浏览，走登录可读接口） */
export function getUnitSentences(params) {
  return request.get('/english/student/sentences', { params });
}

/** 小节分页列表 */
export function getSections(params) {
  return request.get('/english/section/list', { params });
}

/** 新增/更新小节 */
export function saveSection(data) {
  return request.post('/english/section/save', data);
}

/** 删除小节 */
export function deleteSection(id) {
  return request.post('/english/section/delete', null, { params: { id } });
}

/** 语法分页列表 */
export function getGrammars(params) {
  return request.get('/english/grammar/list', { params });
}

/** 新增/更新语法 */
export function saveGrammar(data) {
  return request.post('/english/grammar/save', data);
}

/** AI 批量补齐单元语法点（仅预览，确认后逐条 saveGrammar 入库；生成慢，单独放大超时） */
export function enrichGrammar(params) {
  return request.post('/english/grammar/ai-enrich', null, { params, timeout: 300000 });
}

/** 删除语法 */
export function deleteGrammar(id) {
  return request.post('/english/grammar/delete', null, { params: { id } });
}

/**
 * 批量从免费词典补全音标/释义/例句（只填空字段）。
 * 后端返回 ImportResult：{ total, success, failed, errors }
 */
export function fillDictionary(wordIds) {
  return request.post('/english/word-manager/fill-dictionary', { wordIds }, { timeout: 120000 });
}

/**
 * 为若干单词抓取候选配图（只读，不落库）。
 * 返回 WordImageCandidateView 列表：{ wordId, spell, meaning, candidates: string[] }
 */
export function getWordImageCandidates(wordIds) {
  return request.post('/english/word-image/candidates', { wordIds }, { timeout: 120000 });
}

/**
 * 确认候选图并入库（后端下载图片后回写单词图片地址）。
 * 返回 WordImageView：{ wordId, spell, imageUrl }
 */
export function confirmWordImage(wordId, imageUrl) {
  return request.post('/english/word-image/confirm', { wordId, imageUrl }, { timeout: 120000 });
}

/**
 * 按条件批量补图：缺图且词性为名词/形容词的单词自动取候选图首图入库。
 * 返回 ImportResult：{ total, success, failed, errors }
 */
export function autoFillWordImages(params) {
  return request.post('/english/word-image/auto-fill', params, { timeout: 600000 });
}

/**
 * 手动上传本地图片并入库（multipart，走原生 axios）。
 * 返回 WordImageView：{ wordId, spell, imageUrl }
 */
export async function uploadWordImage(wordId, file) {
  const formData = new FormData();
  formData.append('file', file);
  const response = await axios.post('/api/english/word-image/upload', formData, {
    params: { wordId },
    withCredentials: true,
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 120000,
  });
  if (response.data && response.data.code === 200) {
    return response.data.data;
  }
  throw new Error((response.data && response.data.message) || '图片上传失败');
}

/** 单元分页列表（后台单元管理） */
export function listEnglishUnits(params) {
  return request.get('/english/unit/list', { params });
}

/** 新增/更新单元 */
export function saveEnglishUnit(data) {
  return request.post('/english/unit/save', data);
}

/** 删除单元 */
export function deleteEnglishUnit(id) {
  return request.post('/english/unit/delete', null, { params: { id } });
}

/** 单词分页列表（后台单词管理） */
export function listEnglishWords(params) {
  return request.get('/english/word-manager/list', { params });
}

/** 新增单词 */
export function createEnglishWord(data) {
  return request.post('/english/word-manager/create', data);
}

/** 更新单词 */
export function updateEnglishWord(data) {
  return request.post('/english/word-manager/update', data);
}

/** 删除单词 */
export function deleteEnglishWord(id) {
  return request.post('/english/word-manager/delete', null, { params: { id } });
}

/** Excel 导入单词（multipart） */
export function importEnglishWords(formData) {
  return request.post('/english/word-manager/import', formData, { timeout: 120000 });
}

/** 句子分页列表（后台句库管理） */
export function listEnglishSentences(params) {
  return request.get('/english/sentence/list', { params });
}

/** 新增/更新句子 */
export function saveEnglishSentence(data) {
  return request.post('/english/sentence/save', data);
}

/** 删除句子 */
export function deleteEnglishSentence(id) {
  return request.post('/english/sentence/delete', null, { params: { id } });
}

/** Excel 导入句子（multipart） */
export function importEnglishSentences(formData) {
  return request.post('/english/sentence/import', formData, { timeout: 120000 });
}
