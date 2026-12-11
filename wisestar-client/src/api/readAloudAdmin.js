/**
 * readAloudAdmin.js - 英语课文跟读后台管理 API
 *
 * 后端 EnglishReadAloudApi：
 *   GET  /english/read-aloud/list    → 分页列表（version/grade/term/unit/keyword）
 *   GET  /english/read-aloud/detail  → 详情（含逐句 JSON）
 *   POST /english/read-aloud/save    → 新增/更新
 *   POST /english/read-aloud/delete  → 逻辑删除
 */

import request from './request';

export function listReadAlouds(params) {
  return request.get('/english/read-aloud/list', { params });
}

export function getReadAloudDetail(id) {
  return request.get('/english/read-aloud/detail', { params: { id } });
}

export function saveReadAloud(data) {
  return request.post('/english/read-aloud/save', data);
}

export function deleteReadAloud(id) {
  return request.post('/english/read-aloud/delete', null, { params: { id } });
}
