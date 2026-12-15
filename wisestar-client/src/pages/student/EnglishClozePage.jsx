/**
 * EnglishClozePage.jsx - 学员端英语「完形填空」
 *
 * 功能:
 *   1. 按当前版本/年级/册别/单元加载完形填空（后端首次生成并缓存，每篇 15 空）
 *   2. 左侧文章按 {{n}} 渲染成带编号空位，右侧按空号给出 4 选 1 选项
 *   3. 提交后即时判分并展示解析；结果上报练习记录（最高分/上次/错题本）
 *
 * URL: /student/english/cloze?unit=xxx
 * 被谁引用: App.jsx 路由表；入口来自英语学习中心模块卡
 */

import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Radio, Select, Spin, message } from 'antd';
import useStudentStore from '../../stores/useStudentStore';
import {
  getEnglishCloze,
  getEnglishPracticeLast,
  recordEnglishPractice,
} from '../../api/englishStudent';
import { PracticeRecordModal } from '../../components/student/EnglishPracticeResult';
import { examMeta, examOptions, filterByExam } from '../../utils/examSource';
import HandRaiseButton from '../../components/student/HandRaiseButton';
import './EnglishClozePage.css';

/** 把含 {{n}} 的短文切成「普通文本 / 空位」片段 */
function tokenize(passage) {
  const text = String(passage || '');
  const parts = [];
  const regex = /\{\{\s*(\d+)\s*\}\}/g;
  let last = 0;
  let match = regex.exec(text);
  while (match) {
    if (match.index > last) parts.push({ type: 'text', text: text.slice(last, match.index) });
    parts.push({ type: 'blank', no: Number(match[1]) });
    last = regex.lastIndex;
    match = regex.exec(text);
  }
  if (last < text.length) parts.push({ type: 'text', text: text.slice(last) });
  return parts;
}

/** 选项字母 */
function letter(index) {
  return String.fromCharCode(65 + index);
}

function percent(correct, total) {
  return total ? Math.round((correct / total) * 100) : 0;
}

/** 题目内容键：同一单元内按「篇号-空号」稳定生成 */
function clozeKey(unit, articleNo, no) {
  return `cloze:${unit}:${articleNo}:${no}`;
}

/** 按换行切段；无换行时保留整段 */
function splitParagraphs(passage) {
  const raw = String(passage || '').replace(/\r\n?/g, '\n').trim();
  if (!raw) return [];
  const blocks = raw.split(/\n\s*\n/).map((b) => b.trim()).filter(Boolean);
  if (blocks.length > 1) return blocks;
  return raw.split(/\n+/).map((b) => b.trim()).filter(Boolean);
}

/** 单个空位转成举手/错题本可用的题目视图 */
function toQuestionView(unit, articleNo, blank) {
  const key = clozeKey(unit, articleNo, blank.no);
  const options = blank.options || [];
  return {
    id: key,
    name: `第 ${blank.no} 空`,
    questionType: 'Radio',
    tag: ['完形填空', unit],
    schema: {
      id: key,
      title: `第 ${blank.no} 空`,
      type: 'Radio',
      attribute: options[blank.answerIndex] ? { examCorrectAnswer: options[blank.answerIndex] } : {},
      children: options.map((title, i) => ({ id: `${key}#${i}`, title, type: 'Option' })),
    },
  };
}

export default function EnglishClozePage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const unit = searchParams.get('unit') || '';
  const version = useStudentStore((s) => s.version);
  const grade = useStudentStore((s) => s.grade);
  const term = useStudentStore((s) => s.term);

  const [clozes, setClozes] = useState([]);
  const [activeIndex, setActiveIndex] = useState(0);
  // 真题筛选：全部 / 只看真题 + 省份 + 年份
  const [filterMode, setFilterMode] = useState('all');
  const [filterProvince, setFilterProvince] = useState('');
  const [filterYear, setFilterYear] = useState('');
  const [loading, setLoading] = useState(true);
  const [failed, setFailed] = useState('');
  const [answers, setAnswers] = useState({});
  const [submitted, setSubmitted] = useState(false);
  const [showZh, setShowZh] = useState(false);
  const [lastAnswered, setLastAnswered] = useState(0);
  const [focusNo, setFocusNo] = useState(0);
  const [summary, setSummary] = useState(null);
  const [lastOpen, setLastOpen] = useState(false);
  const [lastLoading, setLastLoading] = useState(false);
  const [lastRecord, setLastRecord] = useState(null);
  const startedAtRef = useRef(Date.now());
  const wrapRef = useRef(null);
  const railRef = useRef(null);

  // 用可用高度约束整页：左文章、右选项各自在容器内滚动，页面本身不滚动
  const measureHeight = useCallback(() => {
    const el = wrapRef.current;
    const parent = el?.parentElement;
    if (!el || !parent) return;
    const top = el.getBoundingClientRect().top + window.scrollY;
    const bottomPadding = parseFloat(getComputedStyle(parent).paddingBottom) || 0;
    const available = Math.floor(window.innerHeight - top - bottomPadding);
    if (available > 0) el.style.height = `${available}px`;
  }, []);

  useLayoutEffect(() => {
    measureHeight();
  });

  useEffect(() => {
    window.addEventListener('resize', measureHeight);
    let observer;
    const header = wrapRef.current?.closest('.sll-page')?.querySelector('.sll-header');
    if (header && typeof ResizeObserver !== 'undefined') {
      observer = new ResizeObserver(measureHeight);
      observer.observe(header);
    }
    return () => {
      window.removeEventListener('resize', measureHeight);
      observer?.disconnect();
    };
  }, [measureHeight]);

  const load = useCallback(() => {
    if (!unit) {
      setLoading(false);
      return;
    }
    setLoading(true);
    setFailed('');
    setAnswers({});
    setSubmitted(false);
    setShowZh(false);
    setSummary(null);
    setLastAnswered(0);
    setFocusNo(0);
    setLastRecord(null);
    startedAtRef.current = Date.now();
    getEnglishCloze({ version, grade, term, unit })
      .then((res) => {
        const list = Array.isArray(res?.data) ? res.data : (res?.data ? [res.data] : []);
        setClozes(list);
        setActiveIndex(0);
        setFilterMode('all');
        setFilterProvince('');
        setFilterYear('');
      })
      .catch((e) => setFailed(e?.message || '完形填空加载失败'))
      .finally(() => setLoading(false));
  }, [version, grade, term, unit]);

  useEffect(() => {
    load();
  }, [load]);

  const options = useMemo(() => examOptions(clozes), [clozes]);
  const visibleClozes = useMemo(
    () => filterByExam(clozes, { mode: filterMode, province: filterProvince, year: filterYear }),
    [clozes, filterMode, filterProvince, filterYear],
  );
  useEffect(() => {
    setActiveIndex(0);
    setAnswers({});
    setSubmitted(false);
    setShowZh(false);
    setSummary(null);
    setLastAnswered(0);
    setFocusNo(0);
    setLastRecord(null);
  }, [filterMode, filterProvince, filterYear]);
  const article = visibleClozes[activeIndex] || null;
  const blanks = article?.blanks || [];
  const articleNo = article?.articleNo || activeIndex + 1;
  const sourceMeta = examMeta(article?.source);

  const resetAnswerState = () => {
    setAnswers({});
    setSubmitted(false);
    setShowZh(false);
    setSummary(null);
    setLastAnswered(0);
    setLastRecord(null);
    startedAtRef.current = Date.now();
  };

  const switchArticle = (index) => {
    setActiveIndex(index);
    resetAnswerState();
    setFocusNo(0);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  const hasNext = activeIndex < visibleClozes.length - 1;
  const answeredCount = blanks.filter((b) => answers[b.no] != null).length;
  const correctCount = blanks.reduce(
    (sum, b) => sum + (answers[b.no] === b.answerIndex ? 1 : 0), 0,
  );

  const pick = (no, oi) => {
    if (submitted) return;
    setLastAnswered(no);
    setFocusNo(no);
    setAnswers((prev) => ({ ...prev, [no]: oi }));
  };

  /** 点文章里的空位编号，滚动到右侧对应题卡 */
  const focusBlank = (no) => {
    setFocusNo(no);
    const card = railRef.current?.querySelector(`[data-no="${no}"]`);
    if (card) card.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
  };

  const reportPractice = () => {
    const items = blanks.map((b) => {
      const key = clozeKey(unit, articleNo, b.no);
      const options = b.options || [];
      const picked = answers[b.no];
      const correct = picked === b.answerIndex ? 1 : 0;
      return {
        questionId: key,
        questionType: 'Radio',
        chapter: unit,
        studentAnswer: picked != null && options[picked] ? `${letter(picked)}. ${options[picked]}` : '',
        correctAnswer: options[b.answerIndex] ? `${letter(b.answerIndex)}. ${options[b.answerIndex]}` : '',
        analysis: b.explanation || '',
        knowledgePoint: b.knowledgePoint || '完形填空',
        tip: b.tip || '',
        correct,
        question: toQuestionView(unit, articleNo, b),
      };
    });
    recordEnglishPractice({
      module: 'cloze',
      version,
      grade,
      term,
      unit,
      durationSeconds: Math.round((Date.now() - startedAtRef.current) / 1000),
      items,
    })
      .then((res) => setSummary(res?.data || null))
      .catch(() => setSummary(null));
  };

  const submit = () => {
    if (answeredCount < blanks.length) {
      message.warning('请完成全部空位后再提交');
      return;
    }
    setSubmitted(true);
    window.scrollTo({ top: 0, behavior: 'smooth' });
    reportPractice();
  };

  const openLast = async () => {
    setLastOpen(true);
    if (lastRecord) return;
    setLastLoading(true);
    try {
      const res = await getEnglishPracticeLast({
        module: 'cloze', unit, excludeId: summary?.recordId || undefined,
      });
      setLastRecord(res?.data || null);
    } catch (e) {
      message.error(e?.message || '加载上次作答失败');
    } finally {
      setLastLoading(false);
    }
  };

  if (loading) {
    return (
      <div className="eng-cloze-wrap" ref={wrapRef}>
        <div className="eng-cloze-loading">
          <Spin size="large" />
          <div className="eng-cloze-loading-text">正在准备本单元完形填空…</div>
        </div>
      </div>
    );
  }

  if (!unit || failed || !article) {
    return (
      <div className="eng-cloze-wrap" ref={wrapRef}>
        <div className="eng-cloze-empty">
          <div className="eng-cloze-empty-title">{!unit ? '未选择单元' : failed || '暂无完形填空内容'}</div>
          {failed && <button type="button" className="eng-cloze-btn" onClick={load}>重新加载</button>}
          {(filterMode !== 'all' || filterProvince || filterYear) && (
            <button
              type="button"
              className="eng-cloze-btn ghost"
              onClick={() => { setFilterMode('all'); setFilterProvince(''); setFilterYear(''); }}
            >
              清除筛选
            </button>
          )}
          <button type="button" className="eng-cloze-btn ghost" onClick={() => navigate('/student/english')}>
            返回英语学习中心
          </button>
        </div>
      </div>
    );
  }

  const paragraphs = splitParagraphs(article.passage);

  return (
    <div className="eng-cloze-wrap" ref={wrapRef}>
      <div className="eng-cloze-head">
        <button type="button" className="eng-cloze-back" onClick={() => navigate('/student/english')}>← 返回学习中心</button>
        <div>
          <div className="eng-cloze-unit">{unit} · 完形填空</div>
          <div className="eng-cloze-title">{article.title || 'Read and choose'}</div>
        </div>
        {submitted ? (
          <div className="eng-cloze-score">
            {correctCount}<small>/{blanks.length} 空</small>
            <span>{percent(correctCount, blanks.length)} 分</span>
            {summary && (
              <span className="eng-cloze-score-history">
                最高 {summary.bestScore ?? percent(correctCount, blanks.length)}
                {summary.previousScore != null ? ` · 上次 ${summary.previousScore}` : ' · 首次'}
                {` · 错题 ${summary.wrongCount ?? 0}`}
              </span>
            )}
          </div>
        ) : (
          <div className="eng-cloze-progress">已答 {answeredCount}/{blanks.length}</div>
        )}
      </div>

      {clozes.some((item) => item.source) && (
        <div className="eng-cloze-filter">
          <Radio.Group
            value={filterMode}
            onChange={(e) => setFilterMode(e.target.value)}
            optionType="button"
            buttonStyle="solid"
            size="small"
            options={[{ label: '全部', value: 'all' }, { label: '只看真题', value: 'exam' }]}
          />
          {options.provinces.length > 0 && (
            <Select
              allowClear
              size="small"
              placeholder="省份"
              value={filterProvince || undefined}
              onChange={(v) => setFilterProvince(v || '')}
              options={options.provinces.map((p) => ({ label: p, value: p }))}
              style={{ width: 130 }}
            />
          )}
          {options.years.length > 0 && (
            <Select
              allowClear
              size="small"
              placeholder="年份"
              value={filterYear || undefined}
              onChange={(v) => setFilterYear(v || '')}
              options={options.years.map((y) => ({ label: `${y} 年`, value: y }))}
              style={{ width: 120 }}
            />
          )}
          <span className="eng-cloze-filter-count">共 {visibleClozes.length} 篇</span>
        </div>
      )}

      {visibleClozes.length > 1 && (
        <div className="eng-cloze-pager">第 {activeIndex + 1} / {visibleClozes.length} 篇 · 做完本篇点「下一篇」继续</div>
      )}

      <div className="eng-cloze-main">
        <article className="eng-cloze-passage">
          <div className="eng-cloze-passage-top">
            <span className="eng-cloze-passage-tag">Cloze</span>
            {article.source && (
              <span className={`eng-cloze-source ${sourceMeta.isExam ? 'is-exam' : ''}`} title={article.source}>
                {sourceMeta.isExam
                  ? `真题${sourceMeta.year ? ` · ${sourceMeta.year}` : ''}${sourceMeta.province ? ` · ${sourceMeta.province}` : ''}`
                  : article.source}
              </span>
            )}
            {submitted && article.passageZh && (
              <button type="button" className="eng-cloze-zh-toggle" onClick={() => setShowZh((v) => !v)}>
                {showZh ? '隐藏译文' : '查看译文'}
              </button>
            )}
          </div>
          <div className="eng-cloze-passage-body">
            {paragraphs.map((paragraph, pi) => (
              <p className="eng-cloze-paragraph" key={pi}>
                {tokenize(paragraph).map((part, idx) => {
                  if (part.type === 'text') {
                    return <span key={`t-${idx}`}>{part.text}</span>;
                  }
                  const picked = answers[part.no];
                  let cls = 'eng-cloze-blank';
                  if (submitted) {
                    cls += picked === blankAnswer(blanks, part.no) ? ' correct' : ' wrong';
                  } else if (picked != null) {
                    cls += ' filled';
                  }
                  if (focusNo === part.no) cls += ' focus';
                  const show = submitted && picked == null ? '' : (picked != null ? letter(picked) : '');
                  return (
                    <button
                      key={`b-${idx}`}
                      type="button"
                      className={cls}
                      onClick={() => focusBlank(part.no)}
                      title={`第 ${part.no} 空`}
                    >
                      {part.no}
                      {show && <em>{show}</em>}
                    </button>
                  );
                })}
              </p>
            ))}
          </div>
          {submitted && showZh && article.passageZh && (
            <div className="eng-cloze-translation">{article.passageZh}</div>
          )}
        </article>

        <div className="eng-cloze-rail" ref={railRef}>
          {blanks.map((b) => {
            const picked = answers[b.no];
            return (
              <div
                className={`eng-cloze-item${focusNo === b.no ? ' focus' : ''}`}
                key={b.no}
                data-no={b.no}
                onMouseEnter={() => setFocusNo(b.no)}
              >
                <div className="eng-cloze-item-head">
                  <span className="eng-cloze-item-no">{b.no}</span>
                  {submitted && (
                    <span className={`eng-cloze-item-flag ${picked === b.answerIndex ? 'ok' : 'bad'}`}>
                      {picked === b.answerIndex ? '对' : '错'}
                    </span>
                  )}
                </div>
                <div className="eng-cloze-opts">
                  {(b.options || []).map((option, oi) => {
                    const isPicked = picked === oi;
                    let cls = 'eng-cloze-opt';
                    if (submitted && oi === b.answerIndex) cls += ' correct';
                    else if (submitted && isPicked) cls += ' wrong';
                    else if (isPicked) cls += ' picked';
                    return (
                      <button
                        key={`${option}-${oi}`}
                        type="button"
                        className={cls}
                        disabled={submitted}
                        onClick={() => pick(b.no, oi)}
                      >
                        <span className="eng-cloze-opt-label">{letter(oi)}</span>
                        <span className="eng-cloze-opt-text">{option}</span>
                      </button>
                    );
                  })}
                </div>
                {submitted && (b.explanation || b.knowledgePoint || b.tip) && (
                  <div className="eng-cloze-explain">
                    {b.explanation ? <div className="eng-cloze-explain-body">{b.explanation}</div> : null}
                    {b.knowledgePoint ? <div className="eng-cloze-explain-kp">考点：{b.knowledgePoint}</div> : null}
                    {b.tip ? <div className="eng-cloze-explain-tip">技巧：{b.tip}</div> : null}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </div>

      <div className="eng-cloze-actions">
        {!submitted ? (
          <button type="button" className="eng-cloze-btn" onClick={submit}>提交答案</button>
        ) : (
          <>
            {hasNext && (
              <button type="button" className="eng-cloze-btn" onClick={() => switchArticle(activeIndex + 1)}>
                下一篇 ›
              </button>
            )}
            <button type="button" className="eng-cloze-btn" onClick={resetAnswerState}>再做一次</button>
            <button type="button" className="eng-cloze-btn ghost" onClick={openLast}>查看上次作答</button>
            <button type="button" className="eng-cloze-btn ghost" onClick={() => navigate('/student/english/review')}>去错题本</button>
          </>
        )}
        {submitted && !hasNext && visibleClozes.length > 1 && (
          <span className="eng-cloze-finish-tip">本单元完形已全部完成</span>
        )}
        <button type="button" className="eng-cloze-btn ghost" onClick={() => navigate('/student/english')}>返回学习中心</button>
      </div>

      {!submitted && blanks.length > 0 && blanks[lastAnswered - 1] && (
        <HandRaiseButton
          question={toQuestionView(unit, articleNo, blanks[lastAnswered - 1])}
          answer={answers[lastAnswered] != null
            ? { type: 'option', optionId: `${clozeKey(unit, articleNo, lastAnswered)}#${answers[lastAnswered]}` }
            : null}
          page="英语完形填空"
          knowledgePointName="完形填空"
          analysis={blanks[lastAnswered - 1]?.explanation || undefined}
          subject="英语"
          chapter={unit}
        />
      )}

      <PracticeRecordModal
        open={lastOpen}
        onCancel={() => setLastOpen(false)}
        record={lastRecord}
        loading={lastLoading}
      />
    </div>
  );
}

function blankAnswer(blanks, no) {
  const blank = blanks.find((b) => b.no === no);
  return blank ? blank.answerIndex : -1;
}
