/**
 * EnglishCenterPage.jsx - 学员端英语学习中心（左侧单元导航 + 右侧单元概览 + 智能复习）
 *
 * 结构（对应「英语学习主界面」参考图）:
 *   左侧：UNIT 竖排导航（当前单元高亮、待复习角标）
 *   右侧：当前单元的 熟练度 + 单词/句子/语法进度 + 四张模块入口卡
 *        （单词通关 / 句式通关 / 语法通关 / 单元练习）
 *   顶部：一键进入智能复习；进入本页按「最近答错 + 复习到期」弹出强制巩固弹窗
 *
 * URL: /student/english
 * 被谁引用: App.jsx 路由表（/student 子路由）；入口来自首页学海研习卡片
 *
 * 数据流:
 *   GET /api/english/student/units → 单元进度
 *   GET /api/english/student/review/candidates → 单元复习候选（用于待复习角标）
 *   GET /api/english/word/drill/completed → 当天是否已完成巩固（服务端判定）
 *   GET /api/english/word/drill → 待巩固单词（强制巩固弹窗）
 */

import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { message } from 'antd';
import {
  BookOutlined,
  MessageOutlined,
  CompassOutlined,
  ReadOutlined,
  CustomerServiceOutlined,
  FlagOutlined,
  FormOutlined,
  SyncOutlined,
} from '@ant-design/icons';
import useStudentStore from '../../stores/useStudentStore';
import useUserStore from '../../stores/useUserStore';
import MasteryLegend from '../../components/common/MasteryLegend';
import {
  getEnglishUnits,
  getEnglishDailySummary,
  getEnglishReviewCandidates,
  getEnglishDrillWords,
  getEnglishDrillCompleted,
  getEnglishPracticeSummary,
  getEnglishWordBook,
} from '../../api/englishStudent';
import WordDrillModal from './WordDrillModal';
import EnglishPracticeHistoryModal from '../../components/student/EnglishPracticeHistoryModal';
import EnglishUnitAside from './EnglishUnitAside';
import './EnglishCenterPage.css';

const TERMS = ['上册', '下册'];

function percent(finished, total) {
  if (!total) return 0;
  return Math.min(100, Math.round((finished / total) * 100));
}

export default function EnglishCenterPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const unitParam = searchParams.get('unit') || '';
  const version = useStudentStore((s) => s.version);
  const grade = useStudentStore((s) => s.grade);
  // 册别由首页统一选择，本页只读展示（不可切换）
  const term = useStudentStore((s) => s.term);
  const userId = useUserStore((s) => s.user?.userId ?? s.user?.id);
  const [units, setUnits] = useState([]);
  const [activeUnit, setActiveUnit] = useState('');
  const [loading, setLoading] = useState(false);
  const [reviewCount, setReviewCount] = useState(0);
  const [drillWords, setDrillWords] = useState([]);
  const [drillOpen, setDrillOpen] = useState(false);
  // 强制巩固的干扰项池：当前单元词库，保证「看英文选中文」始终能凑出四选一
  const [drillPool, setDrillPool] = useState([]);
  // 阅读理解 / 完形填空 / 单元练习的历史最好成绩（按当前单元）
  const [readingSummary, setReadingSummary] = useState(null);
  const [clozeSummary, setClozeSummary] = useState(null);
  const [unitSummary, setUnitSummary] = useState(null);
  const [dailySummary, setDailySummary] = useState(null);
  const [historyModal, setHistoryModal] = useState({ open: false, module: 'unit', title: '' });
  // 强制巩固每个自然天只检查一次，避免切换单元反复请求/弹窗
  const drillChecked = useRef(false);

  const loadUnits = useCallback(() => {
    setLoading(true);
    getEnglishUnits({ version, grade, term })
      .then((res) => {
        const list = res?.data || [];
        setUnits(list);
        setActiveUnit((prev) => (list.some((u) => u.unit === prev) ? prev : (list[0]?.unit || '')));
      })
      .catch(() => message.error('单元加载失败'))
      .finally(() => setLoading(false));
  }, [version, grade, term]);

  useEffect(() => {
    loadUnits();
  }, [loadUnits]);

  // 其它页面点击左侧单元后跳转到本页并带 ?unit=，此处按参数选中对应单元
  useEffect(() => {
    if (unitParam && units.some((u) => u.unit === unitParam)) {
      setActiveUnit(unitParam);
    }
  }, [unitParam, units]);

  // 待复习角标与复习页「单元复习」Tab 取同一份候选，避免角标数字与列表数量打架
  useEffect(() => {
    getEnglishReviewCandidates({ version, grade, term })
      .then((res) => setReviewCount((res?.data || []).length))
      .catch(() => setReviewCount(0));
  }, [version, grade, term]);

  // 今日学习汇报：按自然日统计当前册别学到的单词/句式/语法与练习量
  useEffect(() => {
    if (!userId || !version || !grade || !term) {
      setDailySummary(null);
      return undefined;
    }
    let cancelled = false;
    getEnglishDailySummary({ version, grade, term })
      .then((res) => { if (!cancelled) setDailySummary(res?.data || null); })
      .catch(() => { if (!cancelled) setDailySummary(null); });
    return () => { cancelled = true; };
  }, [userId, version, grade, term]);

  // 进入本页时的强制巩固弹窗：以服务端记录为准（账号维度、跨设备），
  // 仅当当天尚未完成巩固时才拉取待巩固单词并弹出；当天完成后不再弹。
  useEffect(() => {
    if (!userId || !activeUnit || drillChecked.current) {
      return undefined;
    }
    drillChecked.current = true;
    let cancelled = false;
    getEnglishDrillCompleted()
      .then((res) => {
        if (cancelled || res?.data === true) {
          return null;
        }
        // 每天固定 10 词：到期/答错优先，不足用已学词补足；没有已学词时后端按当前单元兜底
        return getEnglishDrillWords({ limit: 10, version, grade, term, unit: activeUnit }).then((wordRes) => {
          if (cancelled) {
            return;
          }
          const list = wordRes?.data || [];
          if (list.length) {
            setDrillWords(list);
            setDrillOpen(true);
          }
        });
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, [userId, activeUnit, version, grade, term]);

  // 强制巩固的干扰项池：随当前单元刷新，供「看英文选中文」凑齐四个不重复释义
  useEffect(() => {
    if (!activeUnit) {
      setDrillPool([]);
      return undefined;
    }
    let cancelled = false;
    getEnglishWordBook({ version, grade, term, unit: activeUnit, current: 1, pageSize: 300 })
      .then((res) => {
        if (cancelled) return;
        const payload = res?.data;
        setDrillPool(payload?.list || (Array.isArray(payload) ? payload : []));
      })
      .catch(() => {
        if (!cancelled) setDrillPool([]);
      });
    return () => {
      cancelled = true;
    };
  }, [activeUnit, version, grade, term]);

  // 切换单元后刷新阅读理解 / 完形填空 / 单元练习的最高分与练习次数
  useEffect(() => {
    if (!activeUnit) {
      return undefined;
    }
    let cancelled = false;
    // 切换单元瞬间先清空，避免短暂显示上一个单元的成绩
    setReadingSummary(null);
    setClozeSummary(null);
    setUnitSummary(null);
    getEnglishPracticeSummary({ module: 'reading', unit: activeUnit })
      .then((res) => {
        if (!cancelled) setReadingSummary(res?.data || null);
      })
      .catch(() => {
        if (!cancelled) setReadingSummary(null);
      });
    getEnglishPracticeSummary({ module: 'cloze', unit: activeUnit })
      .then((res) => {
        if (!cancelled) setClozeSummary(res?.data || null);
      })
      .catch(() => {
        if (!cancelled) setClozeSummary(null);
      });
    getEnglishPracticeSummary({ module: 'unit', unit: activeUnit })
      .then((res) => {
        if (!cancelled) setUnitSummary(res?.data || null);
      })
      .catch(() => {
        if (!cancelled) setUnitSummary(null);
      });
    return () => {
      cancelled = true;
    };
  }, [activeUnit, version, grade, term]);

  const finishDrill = () => {
    setDrillOpen(false);
    getEnglishReviewCandidates({ version, grade, term })
      .then((res) => setReviewCount((res?.data || []).length))
      .catch(() => {});
  };

  const go = (path, unit) => navigate(`${path}?unit=${encodeURIComponent(unit)}`);
  // 左侧单元导航：在本页内切换单元，同时把 ?unit= 同步到地址栏
  const selectUnit = (next) => navigate(`/student/english?unit=${encodeURIComponent(next)}`, { replace: true });

  const active = units.find((u) => u.unit === activeUnit) || units[0];

  // 左单元栏高度对齐右侧详情卡：列表超出时在栏内滚动，避免左栏把整页撑长。
  // 宽屏才启用（窄屏 .eng-master 已改为上下堆叠）。
  const masterRef = useRef(null);
  useLayoutEffect(() => {
    const master = masterRef.current;
    if (!master) return undefined;
    const aside = master.querySelector('.eng-aside');
    const detail = master.querySelector('.eng-detail-card');
    if (!aside || !detail) return undefined;
    const sync = () => {
      if (window.innerWidth <= 760) {
        aside.style.maxHeight = '';
        return;
      }
      aside.style.maxHeight = `${Math.round(detail.getBoundingClientRect().height)}px`;
    };
    sync();
    let observer;
    if (typeof ResizeObserver !== 'undefined') {
      observer = new ResizeObserver(sync);
      observer.observe(detail);
    }
    window.addEventListener('resize', sync);
    return () => {
      observer?.disconnect();
      window.removeEventListener('resize', sync);
    };
  }, [activeUnit, units.length]);

  // 「查看过往记录」：阻止冒泡，避免同时触发卡片进入练习
  const openHistory = (event, module, title) => {
    event.stopPropagation();
    setHistoryModal({ open: true, module, title });
  };

  return (
    <>
    <div className="eng-page eng-page--aside eng-center">
        <div className="eng-hero">
          <div>
            <div className="eng-hero-eyebrow">小鲸智学 · 英语学习航线</div>
            <div className="eng-hero-title">英语学习中心</div>
            <div className="eng-hero-sub">
              {version} · {grade} · 单词 + 句子 + 语法，学练一体，智能复习帮你记得更牢
            </div>
          </div>
          <div className="eng-hero-actions">
            <div className="eng-term" title="册别由首页选择，此处仅展示">
              {TERMS.map((t) => (
                <button
                  key={t}
                  type="button"
                  className={term === t ? 'active' : ''}
                  disabled
                >
                  {t}
                </button>
              ))}
            </div>
            <button type="button" className="eng-review-btn" onClick={() => navigate('/student/english/review')}>
              <SyncOutlined />
              智能复习{reviewCount > 0 ? ` · ${reviewCount}` : ''}
            </button>
          </div>
        </div>

        {active && (
          <div className="eng-daily-report">
            <div className="eng-daily-report-head">
              <span className="eng-daily-report-title">今日学习汇报</span>
              <span className="eng-daily-report-unit">{dailySummary?.date || '今天'}</span>
            </div>
            <div className="eng-daily-report-stats">
              <div className="eng-daily-report-item">
                <b>{dailySummary?.wordCount || 0}<small>个</small></b>
                <span>今日单词</span>
              </div>
              <div className="eng-daily-report-item">
                <b>{dailySummary?.sentenceCount || 0}<small>句</small></b>
                <span>今日句式</span>
              </div>
              <div className="eng-daily-report-item">
                <b>{dailySummary?.grammarCount || 0}<small>点</small></b>
                <span>今日语法</span>
              </div>
              <div className="eng-daily-report-item">
                <b>{dailySummary?.questionCount || 0}<small>题</small></b>
                <span>今日答题</span>
              </div>
            </div>
            <div className="eng-daily-report-tip">
              {dailySummary?.questionCount > 0
                ? `今天答对 ${dailySummary.correctCount || 0} 题，正确率 ${dailySummary.accuracy || 0}%${dailySummary.units?.length ? ` · 涉及 ${dailySummary.units.slice(0, 2).join('、')}${dailySummary.units.length > 2 ? ' 等' : ''}` : ''}`
                : '今天还没有开始英语学习，先从当前单元练 10 分钟吧。'}
            </div>
          </div>
        )}

        {!loading && units.length === 0 && (
          <div className="eng-empty" style={{ marginTop: 20 }}>
            <div className="eng-empty-emoji">🐚</div>
            <div className="eng-empty-title">当前学期暂无英语内容</div>
            <div>换一个版本 / 年级 / 册别，或等待老师录入单元内容</div>
          </div>
        )}

        {active && <MasteryLegend compact />}

        {active && (
          <div className="eng-master" ref={masterRef} style={{ marginTop: 20 }}>
            <EnglishUnitAside units={units} activeUnit={active.unit} onSelect={selectUnit} />

            <div className="eng-detail">
              <div className="eng-detail-card">
                <div className="eng-detail-head">
                  <div className="eng-detail-title">{active.unit}</div>
                  {active.reviewDue > 0 && (
                    <button
                      type="button"
                      className="eng-review-pill"
                      onClick={() => navigate('/student/english/review')}
                    >
                      复习 {active.reviewDue}
                    </button>
                  )}
                </div>
                <div className="eng-detail-tip">
                  本单元共 {active.wordCount || 0} 个单词 · {active.sentenceCount || 0} 个句子 ·
                  {active.grammarCount || 0} 个语法点，逐个点亮你的通关进度吧
                </div>

                <div className="eng-mastery-row">
                  <span className="eng-mastery-label">熟练度</span>
                  <span className="eng-mastery-val">{active.mastery || 0}%</span>
                </div>

                <div className="eng-progress-grid">
                  <div className="eng-progress-item">
                    <div className="eng-stat-label">
                      <span>单词</span>
                      <span>{active.wordCoverage ?? percent(active.wordFinished, active.wordCount)}%</span>
                    </div>
                    <div className="eng-stat-bar">
                      <span style={{ width: `${active.wordCoverage ?? percent(active.wordFinished, active.wordCount)}%` }} />
                    </div>
                  </div>
                  <div className="eng-progress-item">
                    <div className="eng-stat-label">
                      <span>句子</span>
                      <span>{active.sentenceCoverage ?? percent(active.sentenceFinished, active.sentenceCount)}%</span>
                    </div>
                    <div className="eng-stat-bar sentence">
                      <span style={{ width: `${active.sentenceCoverage ?? percent(active.sentenceFinished, active.sentenceCount)}%` }} />
                    </div>
                  </div>
                  <div className="eng-progress-item">
                    <div className="eng-stat-label">
                      <span>语法</span>
                      <span>{active.grammarCoverage ?? percent(active.grammarFinished, active.grammarCount)}%</span>
                    </div>
                    <div className="eng-stat-bar grammar">
                      <span style={{ width: `${active.grammarCoverage ?? percent(active.grammarFinished, active.grammarCount)}%` }} />
                    </div>
                  </div>
                </div>

                <div className="eng-mod-grid">
                  <button
                    type="button"
                    className="eng-mod-card eng-mod-word"
                    onClick={() => go('/student/english/word', active.unit)}
                  >
                    <span className="eng-mod-icon"><BookOutlined /></span>
                    <span className="eng-mod-title">单词通关<em>{active.wordCoverage ?? percent(active.wordFinished, active.wordCount)}%</em></span>
                    <span className="eng-mod-sub">
                      {active.wordFullyMastered != null || active.wordMastered != null
                        ? `完全掌握 ${active.wordFullyMastered ?? active.wordMastered}/${active.wordCount || 0}${active.wordCount > 0 && active.wordFullyMastered >= active.wordCount ? ' · 已通关' : ''}`
                        : '拼写 · 音标 · 释义'}
                    </span>
                    <span className="eng-mod-track"><i style={{ width: `${active.wordCoverage ?? percent(active.wordFinished, active.wordCount)}%` }} /></span>
                  </button>
                  <button
                    type="button"
                    className="eng-mod-card eng-mod-sentence"
                    onClick={() => go('/student/english/sentence', active.unit)}
                  >
                    <span className="eng-mod-icon"><MessageOutlined /></span>
                    <span className="eng-mod-title">句式通关<em>{active.sentenceCoverage ?? percent(active.sentenceFinished, active.sentenceCount)}%</em></span>
                    <span className="eng-mod-sub">
                      {active.sentenceFullyMastered != null || active.sentenceMastered != null
                        ? `完全掌握 ${active.sentenceFullyMastered ?? active.sentenceMastered}/${active.sentenceCount || 0}`
                        : '连词成句 · 情景'}
                    </span>
                    <span className="eng-mod-track"><i style={{ width: `${active.sentenceCoverage ?? percent(active.sentenceFinished, active.sentenceCount)}%` }} /></span>
                  </button>
                  <button
                    type="button"
                    className="eng-mod-card eng-mod-grammar"
                    disabled={!active.grammarCount}
                    onClick={() => go('/student/english/grammar', active.unit)}
                  >
                    <span className="eng-mod-icon"><CompassOutlined /></span>
                    <span className="eng-mod-title">语法通关<em>{active.grammarCoverage ?? 0}%</em></span>
                    <span className="eng-mod-sub">
                      {active.grammarFullyMastered ? '已完全掌握本单元语法' : '语法单选 · 变形 · 改写'}
                    </span>
                    <span className="eng-mod-track"><i style={{ width: `${active.grammarCoverage ?? 0}%` }} /></span>
                  </button>
                  <button
                    type="button"
                    className="eng-mod-card eng-mod-reading"
                    onClick={() => go('/student/english/reading', active.unit)}
                  >
                    <span className="eng-mod-icon"><ReadOutlined /></span>
                    <span className="eng-mod-title">阅读理解</span>
                    {readingSummary?.attempts > 0 ? (
                      <>
                        <span className="eng-mod-sub">
                          最高 {readingSummary.bestScore} 分 · 已练 {readingSummary.attempts} 次
                        </span>
                        <span
                          className="eng-mod-history"
                          role="link"
                          tabIndex={0}
                          onClick={(event) => openHistory(event, 'reading', '阅读理解')}
                          onKeyDown={(event) => {
                            if (event.key === 'Enter' || event.key === ' ') {
                              event.preventDefault();
                              openHistory(event, 'reading', '阅读理解');
                            }
                          }}
                        >
                          查看过往记录 ›
                        </span>
                      </>
                    ) : (
                      <span className="eng-mod-sub">短文 · 选择题 · 点击开始</span>
                    )}
                  </button>
                  <button
                    type="button"
                    className="eng-mod-card eng-mod-cloze"
                    onClick={() => go('/student/english/cloze', active.unit)}
                  >
                    <span className="eng-mod-icon"><FormOutlined /></span>
                    <span className="eng-mod-title">完形填空</span>
                    {clozeSummary?.attempts > 0 ? (
                      <>
                        <span className="eng-mod-sub">
                          最高 {clozeSummary.bestScore} 分 · 已练 {clozeSummary.attempts} 次
                        </span>
                        <span
                          className="eng-mod-history"
                          role="link"
                          tabIndex={0}
                          onClick={(event) => openHistory(event, 'cloze', '完形填空')}
                          onKeyDown={(event) => {
                            if (event.key === 'Enter' || event.key === ' ') {
                              event.preventDefault();
                              openHistory(event, 'cloze', '完形填空');
                            }
                          }}
                        >
                          查看过往记录 ›
                        </span>
                      </>
                    ) : (
                      <span className="eng-mod-sub">短文 · 选词填空 · 点击开始</span>
                    )}
                  </button>
                  <button
                    type="button"
                    className="eng-mod-card eng-mod-readaloud"
                    onClick={() => go('/student/english/read-aloud', active.unit)}
                  >
                    <span className="eng-mod-icon"><CustomerServiceOutlined /></span>
                    <span className="eng-mod-title">课本跟读</span>
                    <span className="eng-mod-sub">听原音 · 录音跟读</span>
                  </button>
                  <button
                    type="button"
                    className="eng-mod-card eng-mod-unit"
                    onClick={() => go('/student/english/unit-practice', active.unit)}
                  >
                    <span className="eng-mod-icon"><FlagOutlined /></span>
                    <span className="eng-mod-title">单元练习</span>
                    {unitSummary?.attempts > 0 ? (
                      <>
                        <span className="eng-mod-sub">
                          最高 {unitSummary.bestScore} 分 · 已练 {unitSummary.attempts} 次
                        </span>
                        <span
                          className="eng-mod-history"
                          role="link"
                          tabIndex={0}
                          onClick={(event) => openHistory(event, 'unit', '单元练习')}
                          onKeyDown={(event) => {
                            if (event.key === 'Enter' || event.key === ' ') {
                              event.preventDefault();
                              openHistory(event, 'unit', '单元练习');
                            }
                          }}
                        >
                          查看过往记录 ›
                        </span>
                      </>
                    ) : (
                      <span className="eng-mod-sub">本单元综合题 · 点击开始</span>
                    )}
                  </button>
                </div>
              </div>
            </div>
          </div>
        )}

      </div>

      <WordDrillModal open={drillOpen} words={drillWords} pool={drillPool} onFinish={finishDrill} />

      <EnglishPracticeHistoryModal
        open={historyModal.open}
        module={historyModal.module}
        unit={active?.unit || activeUnit}
        title={historyModal.title}
        onCancel={() => setHistoryModal((prev) => ({ ...prev, open: false }))}
      />
    </>
  );
}
