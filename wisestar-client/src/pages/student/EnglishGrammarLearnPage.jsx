/**
 * EnglishGrammarLearnPage.jsx - 学员端英语重点语法（只读学习）
 *
 * 功能:
 *   1. 左侧单元导航 + 中间内容容器（与学习中心 / 单词通关同构、同宽）
 *   2. 展示单元重点语法：讲解 + 结构 + 课本原文 + 例句 + 例题解析（可朗读）
 *   3. 语法为只读知识呈现，不参与熟练度与复习队列
 *   4. 本单元练习只提供跳转入口，实际作答在独立界面 EnglishGrammarPracticePage
 *
 * URL: /student/english/grammar?unit=xxx
 * 被谁引用: App.jsx 路由表；入口来自英语学习中心单元卡片「重点语法」
 *
 * 数据流:
 *   GET /api/english/student/grammars?version&grade&term&unit → 单元语法
 *   POST /api/english/student/unit-paper (module=语法)        → 取本单元真实语法练习题量（仅展示）
 *
 * 注意：练习入口不能用 /student/detect/units 判定。检测树部分年级是外研 Module
 * （如九年级「Module 1 Wonders of the world」），英语内容包是人教版 Unit
 * （「Unit 1 The Changing World」），matchDetectUnit 匹配不到会让入口误判为 0 题、
 * 显示「暂无绑定练习」。题量以真实语法组卷结果为准。
 */

import { useCallback, useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Spin, message } from 'antd';
import useStudentStore from '../../stores/useStudentStore';
import { getEnglishGrammars, getEnglishUnitPaper, getEnglishUnits } from '../../api/englishStudent';
import { speakEnglish } from '../../utils/english';
import './EnglishCenterPage.css';

/** 解析后端 JSON 字符串列（examples/exercises），容错为空数组 */
function parseList(raw) {
  if (!raw) return [];
  try {
    const value = typeof raw === 'string' ? JSON.parse(raw) : raw;
    return Array.isArray(value) ? value : [];
  } catch {
    return [];
  }
}

/** 例句既可能是纯字符串，也可能是 {en, zh} / {text} 结构，统一取英文文本 */
function exampleText(item) {
  if (item == null) return '';
  if (typeof item === 'string') return item;
  return item.en || item.text || item.example || '';
}

/** 例句中文（可选） */
function exampleZh(item) {
  if (item == null || typeof item === 'string') return '';
  return item.zh || '';
}

/** 例题正确答案文本：答案可能是字符串、选项字母或数组 */
function answerText(answer) {
  if (answer == null) return '';
  if (Array.isArray(answer)) return answer.join(' / ');
  return String(answer);
}

/** 选项序号字母，供题干选项与答案对照 */
const OPTION_LETTERS = ['A', 'B', 'C', 'D', 'E', 'F'];

/** 学习步骤序号：按当前语法点实际拥有的区块顺序编号，避免缺块时出现空号 */
const STEP_MARKS = ['①', '②', '③', '④', '⑤', '⑥'];

/** 讲解段落按换行拆分为多段，避免长文本挤成一块 */
function splitParagraphs(text) {
  return String(text || '')
    .split(/\n+/)
    .map((line) => line.trim())
    .filter(Boolean);
}

export default function EnglishGrammarLearnPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const unit = searchParams.get('unit') || '';
  const version = useStudentStore((s) => s.version);
  const grade = useStudentStore((s) => s.grade);
  const term = useStudentStore((s) => s.term);
  const activeSubject = useStudentStore((s) => s.activeSubject);

  const [list, setList] = useState([]);
  const [loading, setLoading] = useState(true);
  // 本单元可用练习题量（用于练习入口展示，失败静默为 0）
  const [questionCount, setQuestionCount] = useState(0);
  // 语法通关进度：与学习中心、语法练习共用同一份加权覆盖度
  const [progress, setProgress] = useState(null);

  const load = useCallback(() => {
    if (!unit) {
      setLoading(false);
      return;
    }
    setLoading(true);
    getEnglishGrammars({ version, grade, term, unit })
      .then((res) => setList(res?.data || []))
      .catch(() => message.error('语法加载失败'))
      .finally(() => setLoading(false));
  }, [version, grade, term, unit]);

  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    if (!unit) {
      setProgress(null);
      return undefined;
    }
    let cancelled = false;
    getEnglishUnits({ version, grade, term })
      .then((res) => {
        if (cancelled) return;
        const list = res?.data || [];
        setProgress(list.find((item) => item.unit === unit) || null);
      })
      .catch(() => { if (!cancelled) setProgress(null); });
    return () => { cancelled = true; };
  }, [version, grade, term, unit]);

  // 仅取本单元真实语法练习题量用于入口展示；实际作答在独立的语法练习页完成。
  // 以语法组卷结果为准（不再用检测单元匹配，避免九年级 Module/Unit 错配导致误判 0 题）。
  useEffect(() => {
    if (!unit) {
      setQuestionCount(0);
      return undefined;
    }
    let cancelled = false;
    getEnglishUnitPaper({ version, grade, term, unit, module: '语法', questionCount: 24 })
      .then((res) => {
        if (!cancelled) setQuestionCount((res?.data || []).length);
      })
      .catch(() => { if (!cancelled) setQuestionCount(0); });
    return () => { cancelled = true; };
  }, [version, grade, term, unit]);

  if (loading) {
    return <div className="eng-learn-wrap"><Spin /></div>;
  }

  if (!unit || list.length === 0) {
    return (
      <div className="eng-learn-wrap">
        <div className="eng-empty">
          <div className="eng-empty-emoji">🐚</div>
          <div className="eng-empty-title">{unit ? '该单元暂无重点语法' : '未选择单元'}</div>
          <button type="button" className="eng-btn eng-btn-primary" onClick={() => navigate('/student/english')}>
            返回英语学习中心
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="eng-page eng-page--aside">
      <div className="eng-master">
        <div className="eng-detail">
          <div className="eng-detail-card">
            <div className="eng-detail-head">
              <div className="eng-detail-title">
                {unit}<span className="eng-detail-title-sub">重点语法</span>
              </div>
              <div className="eng-word-progress">
                <span className="eng-word-progress-label">语法</span>
                <span className="eng-word-progress-track">
                  <span className="eng-word-progress-fill" style={{ width: `${progress?.grammarCoverage ?? 0}%` }} />
                </span>
                <span className="eng-word-progress-count">
                  {progress?.grammarCoverage ?? 0}%{progress?.grammarFullyMastered ? ' · 完全掌握' : ''}
                </span>
              </div>
              {questionCount > 0 && (
                <button
                  type="button"
                  className="eng-review-pill"
                  onClick={() => navigate(`/student/english/grammar-practice?unit=${encodeURIComponent(unit)}&subjectId=${encodeURIComponent(activeSubject || '1003')}`)}
                >
                  练习 {questionCount}
                </button>
              )}
            </div>
            <div className="eng-detail-tip">
              本单元共 {list.length} 条语法点，学完单词和句子再来巩固一下
            </div>

            <div className="eng-grammar-list" style={{ marginTop: 18 }}>
              {list.map((item, idx) => {
                const samples = parseList(item.samples);
                const examples = samples.length > 0 ? samples : parseList(item.examples);
                // 例句按句子长度从短到长排列，形成「由浅入深」的观察顺序
                const orderedExamples = [...examples].sort(
                  (a, b) => exampleText(a).length - exampleText(b).length,
                );
                const textbook = parseList(item.textbook);
                // 例题只保留选择题，避免非选择题混入造成「同一内容换题型重复考」
                const exercises = parseList(item.exercises)
                  .filter((ex) => Array.isArray(ex?.options) && ex.options.length > 0)
                  .slice(0, 3);
                const contentParagraphs = splitParagraphs(item.content)
                  .filter((line) => line !== (item.title || '').trim());
                let stepIndex = 0;
                const nextStep = () => STEP_MARKS[stepIndex++] || '';
                return (
                  <div className="eng-grammar-card" key={item.id || `${unit}-${idx}`}>
                    <div className="eng-grammar-head">
                      <span className="eng-grammar-index">{idx + 1}</span>
                      <span className="eng-grammar-title">{item.title}</span>
                    </div>

                    {textbook.length > 0 && (
                      <div className="eng-grammar-block">
                        <div className="eng-grammar-examples-label">{nextStep()} 先观察 · 课本原句</div>
                        <ul className="eng-grammar-textbook">
                          {textbook.map((line, i) => {
                            const en = exampleText(line);
                            const zh = exampleZh(line);
                            const source = typeof line === 'object' && line ? (line.source || '') : '';
                            return (
                              <li key={`${item.id || idx}-tb-${i}`}>
                                <span className="eng-grammar-en">{en}</span>
                                {zh && <span className="eng-grammar-zh">{zh}</span>}
                                {source && <span className="eng-grammar-source">{source}</span>}
                                {en && (
                                  <button
                                    type="button"
                                    className="eng-grammar-sound"
                                    title="朗读课本原文"
                                    onClick={() => speakEnglish(en)}
                                  >
                                    朗读
                                  </button>
                                )}
                              </li>
                            );
                          })}
                        </ul>
                      </div>
                    )}

                    {item.structure && (
                      <div className="eng-grammar-block eng-grammar-structure">
                        <div className="eng-grammar-examples-label">{nextStep()} 找规律 · 句子是怎么搭起来的</div>
                        <div className="eng-grammar-structure-text">{item.structure}</div>
                      </div>
                    )}

                    {contentParagraphs.length > 0 && (
                      <div className="eng-grammar-block eng-grammar-rule">
                        <div className="eng-grammar-examples-label">{nextStep()} 规律小结</div>
                        <div className="eng-grammar-content">
                          {contentParagraphs.map((line, i) => (
                            <p key={`${item.id || idx}-p-${i}`}>{line}</p>
                          ))}
                        </div>
                      </div>
                    )}

                    {orderedExamples.length > 0 && (
                      <div className="eng-grammar-examples">
                        <div className="eng-grammar-examples-label">{nextStep()} 试着读 · 例句由短到长</div>
                        <ul>
                          {orderedExamples.map((ex, i) => {
                            const en = exampleText(ex);
                            const zh = exampleZh(ex);
                            const note = typeof ex === 'object' && ex ? (ex.note || ex.explanation || '') : '';
                            return (
                              <li key={`${item.id || idx}-ex-${i}`}>
                                <span className="eng-grammar-en">{en}</span>
                                {zh && <span className="eng-grammar-zh">{zh}</span>}
                                {note && <span className="eng-grammar-note">{note}</span>}
                                {en && (
                                  <button
                                    type="button"
                                    className="eng-grammar-sound"
                                    title="朗读例句"
                                    onClick={() => speakEnglish(en)}
                                  >
                                    朗读
                                  </button>
                                )}
                              </li>
                            );
                          })}
                        </ul>
                      </div>
                    )}

                    {exercises.length > 0 && (
                      <div className="eng-grammar-block eng-grammar-exercises">
                        <div className="eng-grammar-examples-label">{nextStep()} 小挑战 · 选一选</div>
                        <ol>
                          {exercises.map((ex, i) => {
                            const options = Array.isArray(ex?.options) ? ex.options : [];
                            const answer = answerText(ex?.answer);
                            const answerIndex = options.findIndex((option) => String(option) === answer);
                            return (
                              <li key={`${item.id || idx}-qs-${i}`}>
                                <div className="eng-grammar-q">{ex?.q || ex?.stem || ''}</div>
                                {options.length > 0 && (
                                  <div className="eng-grammar-options">
                                    {options.map((option, oi) => (
                                      <span
                                        key={`${item.id || idx}-opt-${i}-${oi}`}
                                        className={`eng-grammar-option${
                                          answer === String(option) ? ' is-answer' : ''
                                        }`}
                                      >
                                        <span className="eng-grammar-option-letter">
                                          {OPTION_LETTERS[oi] || oi + 1}
                                        </span>
                                        {option}
                                      </span>
                                    ))}
                                  </div>
                                )}
                                <div className="eng-grammar-answer">
                                  <span className="eng-grammar-answer-label">答案：</span>
                                  {answerIndex >= 0 ? `${OPTION_LETTERS[answerIndex] || answerIndex + 1}. ` : ''}
                                  {answer || '见解析'}
                                </div>
                                {ex?.explanation && (
                                  <div className="eng-grammar-explanation">
                                    <span className="eng-grammar-explanation-label">解析：</span>
                                    {ex.explanation}
                                  </div>
                                )}
                              </li>
                            );
                          })}
                        </ol>
                      </div>
                    )}
                  </div>
                );
              })}
            </div>

            {/* 本单元练习：只提供跳转入口，实际作答在独立的语法练习页完成 */}
            <div className="eng-grammar-list" style={{ marginTop: 20 }}>
              <div className="eng-grammar-card">
                <div className="eng-grammar-head">
                  <span className="eng-grammar-index">📝</span>
                  <span className="eng-grammar-title">本单元练习</span>
                  {questionCount > 0 && (
                    <span style={{ marginLeft: 8, color: '#8aa4bd', fontSize: 13 }}>共 {questionCount} 题</span>
                  )}
                </div>
                <div className="eng-grammar-content">
                  {questionCount > 0
                    ? '语法学完了，去练习里实际做一遍，边做边巩固。'
                    : '该单元暂无绑定练习，先去学习单词和句子吧。'}
                </div>
                {questionCount > 0 && (
                  <div style={{ marginTop: 12 }}>
                    <button
                      type="button"
                      className="eng-btn eng-btn-primary"
                      onClick={() => navigate(`/student/english/grammar-practice?unit=${encodeURIComponent(unit)}&subjectId=${encodeURIComponent(activeSubject || '1003')}`)}
                    >
                      进入语法练习
                    </button>
                  </div>
                )}
              </div>
            </div>

            <div className="eng-actions">
              <button type="button" className="eng-btn eng-btn-ghost" onClick={() => navigate('/student/english')}>
                返回学习中心
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
