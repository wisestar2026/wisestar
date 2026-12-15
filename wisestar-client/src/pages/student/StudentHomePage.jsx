/**
 * StudentHomePage.jsx - 学生端首页（小鲸智学 · 航海驾驶舱布局）
 *
 * 布局（参考设计稿「小鲸智学」主界面）:
 *   +--------------------------------------------------------------+
 *   |  商城   |          ⛵ 整张船图（仅展示，不可点击）            |   ← 同一容器
 *   |  错题本 |       「开始学习」按钮浮于船图下方，是唯一入口       |
 *   |  今日任务|                                                    |
 *   +--------------------------------------------------------------+
 *        ↑ 右侧「今日数据/积分引导/签到/总结」四张悬浮卡片：默认只露出图标贴在右缘，
 *          点击图标才展开为悬浮窗，不占布局
 *        ↑ 容器浮于「虚化背景」之上（.slh-root::before backdrop-filter），与背景不在同一平面
 *
 * 功能保持不变（仅重排布局）:
 *   - 船图仅展示；仅「开始学习」按钮进入学习（英语学科指向英语学习中心）
 *   - 荣誉商城 / 错题本 / 今日任务（任务改为右侧抽屉展示，含完成结算）
 *   - 今日学习数据总览 / 今日积分获取引导 / 每日签到 / 学习档案 / 今日学习总结 → 右缘图标悬浮卡（默认只露图标）
 *   - 在线时长宝箱 → 可拖动悬浮条（位置本地记忆）
 *
 * 个人信息（学号/证书/头衔/积分）展示在顶部状态栏（StudentLayout），不再占用首页容器
 *
 * 纯净学习模式: 隐藏商城入口、积分/学习币、积分引导、签到等激励模块
 *
 * 被谁引用: App.jsx 路由表（/student 子路由 index）
 * 依赖: react-router-dom(useNavigate)、useStudentStore、./StudentHomePage.css
 */

import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Button, Checkbox, Drawer, Modal, Spin, message } from 'antd';
import useStudentStore, { SUBJECTS } from '../../stores/useStudentStore';
import { getStudentStats, getMyToday, getCheckin, doCheckin } from '../../api/student';
import { getDetectUnits } from '../../api/detect';
import { getEnglishUnits } from '../../api/englishStudent';
import { listMyStudentTasks, completeStudentTask } from '../../api/studentTask';
import { getMyStudySummary } from '../../api/studentStudy';
import IconTile from '../../components/common/IconTile';
import OnlineChestFloat from './OnlineChestFloat';
import './StudentHomePage.css';

/**
 * 右侧可折叠悬浮卡片（标题栏点击展开/收起，默认收起）。
 */
function FloatCard({ title, icon, tone = 'sky', defaultOpen = false, headExtra, children, className = '' }) {
  const [open, setOpen] = useState(defaultOpen);
  return (
    <div className={`slh-float-card ${open ? 'is-open' : ''} ${className}`}>
      <button
        type="button"
        className="slh-float-head"
        onClick={() => setOpen((o) => !o)}
        title={title}
        aria-label={title}
        aria-expanded={open}
      >
        <IconTile emoji={icon} tone={tone} size="xs" />
        <span className="slh-float-title">{title}</span>
        {headExtra && <span className="slh-float-extra">{headExtra}</span>}
        <span className="slh-float-caret">{open ? '▾' : '▸'}</span>
      </button>
      {open && <div className="slh-float-body">{children}</div>}
    </div>
  );
}

export default function StudentHomePage() {
  const navigate = useNavigate();
  const { pureMode } = useStudentStore();
  const activeSubject = useStudentStore((s) => s.activeSubject);
  const getVisibleSubjects = useStudentStore((s) => s.getVisibleSubjects);
  // 学科按当前选择（真实学科优先，随下拉切换变化）
  const visibleSubjects = getVisibleSubjects();
  const subject = visibleSubjects.find((s) => s.key === activeSubject)
    || SUBJECTS.find((s) => s.key === activeSubject)
    || SUBJECTS[1];
  // 英语学科：开始学习指向独立的英语学习中心（真 key 为学科 ID，如 1003；兼容 mock 'english'）
  const isEnglish = subject?.name === '英语' || subject?.key === 'english' || subject?.key === '1003';
  const studyPath = isEnglish ? '/student/english' : '/student/study';

  // 真实学习统计（基于练习记录聚合；未加载时为 0）
  const [stats, setStats] = useState(null);
  useEffect(() => {
    getStudentStats().then((res) => setStats(res?.data || null)).catch(() => setStats(null));
  }, []);

  // 今日总览 + 积分获取引导（统一账本）
  const [todayView, setTodayView] = useState(null);
  useEffect(() => {
    getMyToday().then((res) => setTodayView(res?.data || null)).catch(() => setTodayView(null));
  }, []);
  // 引导跳转目标 → 学员端路由
  const guideRoute = (target) => (target === 'wrong' || target === 'weak' ? '/student/wrong' : '/student/study');

  // 今日任务（学管师/老师当天发布，按发布时间升序）
  const [tasks, setTasks] = useState([]);
  useEffect(() => {
    listMyStudentTasks().then((res) => setTasks(res?.data || [])).catch(() => setTasks([]));
  }, []);
  const [taskOpen, setTaskOpen] = useState(false);
  // 学习检测统一入口：选单元后二选一（知识点检测 / 学习诊断）
  const [assessOpen, setAssessOpen] = useState(false);
  const [assessUnits, setAssessUnits] = useState([]);
  const [assessUnitIds, setAssessUnitIds] = useState([]);
  const [assessLoading, setAssessLoading] = useState(false);
  useEffect(() => {
    if (!assessOpen) return;
    setAssessLoading(true);
    const { grade: g, term: t, version: v } = useStudentStore.getState();
    const load = isEnglish
      ? getEnglishUnits({ version: v, grade: g, term: t }).then((res) => ({
        data: (res?.data || []).map((u) => ({
          id: u.unit,
          name: u.unit,
          questionCount: (u.wordCount || 0) + (u.sentenceCount || 0) + (u.grammarCount || 0),
        })),
      }))
      : getDetectUnits({ subjectId: activeSubject, grade: g, term: t });
    load
      .then((res) => {
        const list = res?.data || [];
        setAssessUnits(list);
        setAssessUnitIds((prev) => {
          const valid = prev.filter((id) => list.some((u) => u.id === id));
          return valid.length > 0 ? valid : (list[0] ? [list[0].id] : []);
        });
      })
      .catch(() => setAssessUnits([]))
      .finally(() => setAssessLoading(false));
  }, [assessOpen, activeSubject, isEnglish]);
  const startAssess = (mode) => {
    if (assessUnitIds.length === 0) {
      message.warning('请至少选择一个单元');
      return;
    }
    setAssessOpen(false);
    if (mode === 'diagnose') {
      // 诊断卷按所选单元出题：首页把单元名带进诊断页，避免回落到整册全部单元
      const names = assessUnits.filter((u) => assessUnitIds.includes(u.id)).map((u) => u.name);
      navigate(`/student/diagnose?units=${encodeURIComponent(names.join(','))}`);
      return;
    }
    navigate(`/student/detect?unitIds=${encodeURIComponent(assessUnitIds.join(','))}`);
  };
  const [completingTaskId, setCompletingTaskId] = useState(null);
  const pendingTaskCount = tasks.filter((t) => t.status !== 'completed').length;

  // 每日签到状态（固定学习币，每自然日一次）
  const [checkin, setCheckin] = useState(null);
  const [checkinLoading, setCheckinLoading] = useState(false);
  useEffect(() => {
    getCheckin().then((res) => setCheckin(res?.data || null)).catch(() => setCheckin(null));
  }, []);

  // 领取签到奖励
  const handleCheckin = async () => {
    setCheckinLoading(true);
    try {
      const res = await doCheckin();
      const data = res?.data || null;
      setCheckin(data);
      if (data?.firstTime) message.success(data.message || `签到成功，学习币 +${data.coins}`);
      else message.info(data?.message || '今日已签到');
    } catch (e) {
      message.error(e?.message || '签到失败，请稍后重试');
    } finally {
      setCheckinLoading(false);
    }
  };

  // 完成任务并结算学习币
  const handleCompleteTask = async (task) => {
    if (!task || task.status === 'completed') return;
    setCompletingTaskId(task.id);
    try {
      const res = await completeStudentTask(task.id);
      const data = res?.data || null;
      setTasks((prev) => prev.map((t) => (t.id === task.id ? { ...t, status: 'completed' } : t)));
      if (data?.firstTime) message.success(data.message || `任务完成，学习币 +${data.coins}`);
      else message.info(data?.message || '任务已完成');
    } catch (e) {
      message.error(e?.message || '操作失败，请稍后重试');
    } finally {
      setCompletingTaskId(null);
    }
  };

  // 今日学习总结（会话累计满 60 分钟后由系统生成）
  const [summary, setSummary] = useState(null);
  useEffect(() => {
    getMyStudySummary().then((res) => setSummary(res?.data || null)).catch(() => setSummary(null));
  }, []);

  // 真实学习统计：总学币 = 分科学币合计
  const coinsBySubject = stats?.coinsBySubject || [];
  const totalCoins = coinsBySubject.reduce((sum, c) => sum + c.coins, 0) + (stats?.manualCoins || 0);

  return (
    <div className="sll-page-enter slh-root">
      {/* ---- 主容器：左栏入口 + 整张船图按钮（同一容器，无分隔） ---- */}
      <div className="slh-panel">
        <aside className="slh-side">
          {!pureMode && (
            <button type="button" className="slh-side-btn slh-side-mall" onClick={() => navigate('/student/mall')}>
              <span className="slh-side-emoji">🎁</span>
              <span className="slh-side-main">商城</span>
              <span className="slh-side-sub">学习币 {totalCoins}</span>
            </button>
          )}
          <button type="button" className="slh-side-btn slh-side-wrong" onClick={() => navigate('/student/wrong')}>
            <span className="slh-side-emoji">📕</span>
            <span className="slh-side-main">错题本</span>
            <span className="slh-side-sub">订正涨积分</span>
          </button>
          <button type="button" className="slh-side-btn slh-side-task" onClick={() => setTaskOpen(true)}>
            <span className="slh-side-emoji">🗓️</span>
            <span className="slh-side-main">今日任务</span>
            <span className="slh-side-sub">
              {pendingTaskCount > 0 ? `${pendingTaskCount} 项待完成` : '全部完成'}
            </span>
          </button>
          <button type="button" className="slh-side-btn slh-side-detect" onClick={() => setAssessOpen(true)}>
            <span className="slh-side-emoji">🎯</span>
            <span className="slh-side-main">学习检测</span>
            <span className="slh-side-sub">知识点检测 / 学习诊断</span>
          </button>
        </aside>

        <div className="slh-stage">
          {/* 船图仅作展示，不可点击 */}
          <div className="slh-ship-wrap" aria-hidden="true">
            <img className="slh-ship" src="/student-assets/ship-start.webp" alt="" />
          </div>
          {/* 仅「开始学习」按钮可进入学习界面 */}
          <button
            type="button"
            className="slh-start"
            onClick={() => navigate(studyPath)}
            aria-label={`开始学习 · ${subject.name}`}
          >
            <span className="slh-start-btn">
              <span className="slh-start-play" aria-hidden="true">▶</span>
              <span className="slh-start-text">开始学习</span>
            </span>
          </button>
        </div>
      </div>

      {/* ---- 右侧悬浮卡片：绝对定位，浮在容器之上，默认收起、不占布局 ---- */}
      <aside className="slh-float">
        <FloatCard title="今日学习数据总览" icon="🌊" tone="sky">
          <div className="slh-data-grid">
            <div className="slh-data-item">
              <IconTile emoji="⏱️" tone="sky" size="sm" />
              <div>
                <div className="slh-data-num">{(stats?.today?.minutes) ?? 0}<small>分钟</small></div>
                <div className="slh-data-label">今日学习时长</div>
              </div>
            </div>
            <div className="slh-data-item">
              <IconTile emoji="🧩" tone="green" size="sm" />
              <div>
                <div className="slh-data-num">{(stats?.today?.questionCount) ?? 0}<small>题</small></div>
                <div className="slh-data-label">今日答题</div>
              </div>
            </div>
            {!pureMode && (
              <>
                <div className="slh-data-item">
                  <IconTile emoji="⭐" tone="gold" size="sm" />
                  <div>
                    <div className="slh-data-num">+{(stats?.today?.points) ?? 0}<small>积分</small></div>
                    <div className="slh-data-label">今日获得积分</div>
                  </div>
                </div>
                <div className="slh-data-item">
                  <IconTile emoji="🐚" tone="orange" size="sm" />
                  <div>
                    <div className="slh-data-num">+{(stats?.today?.coins) ?? 0}<small>币</small></div>
                    <div className="slh-data-label">今日获得学习币</div>
                  </div>
                </div>
              </>
            )}
          </div>
        </FloatCard>

        {/* 积分获取引导（主动预习/练习/试炼/订正错题/攻克薄弱） */}
        {!pureMode && todayView?.guides?.length > 0 && (
          <FloatCard title="今日积分获取引导" icon="⭐" tone="gold">
            {todayView.guides.map((g) => (
              <div
                key={g.actionType}
                className="slh-guide-item"
                style={{ cursor: 'pointer' }}
                onClick={() => navigate(guideRoute(g.target))}
              >
                <IconTile emoji={g.done ? '✅' : '➕'} tone={g.done ? 'green' : 'slate'} size="xs" round />
                <span className="slh-guide-label">
                  {g.label}
                  <span className="slh-guide-desc"> · 积分+{g.points} 币+{g.coins}</span>
                </span>
              </div>
            ))}
          </FloatCard>
        )}

        {/* 每日签到（固定学习币，每自然日一次） */}
        {!pureMode && (
          <FloatCard title="每日签到" icon="📅" tone="gold">
            <div className="slh-guide-item">
              <IconTile emoji={checkin?.checkedToday ? '✅' : '➕'} tone={checkin?.checkedToday ? 'green' : 'slate'} size="xs" round />
              <span className="slh-guide-label">
                {checkin?.checkedToday
                  ? '今日已签到，明天再来'
                  : `签到即可领取学习币 +${checkin?.coins ?? 10}`}
              </span>
              {!checkin?.checkedToday && (
                <Button type="primary" size="small" loading={checkinLoading} onClick={handleCheckin}>签到</Button>
              )}
            </div>
          </FloatCard>
        )}

        {/* 学习档案（非激励模块，纯净模式也显示）：悬浮小图标，点击展开进入我的档案 */}
        <FloatCard title="学习档案" icon="📘" tone="green">
          <div
            className="slh-guide-item"
            style={{ cursor: 'pointer' }}
            onClick={() => navigate('/student/archive')}
          >
            <IconTile emoji="📖" tone="green" size="xs" round />
            <span className="slh-guide-label">
              查看我的学习档案
              <span className="slh-guide-desc"> · 目标规划 / 上课记录 / 学期报告</span>
            </span>
          </div>
        </FloatCard>

        {/* 今日学习总结（学习时长累计满 1 小时后自动生成） */}
        {(summary?.parentContent || summary?.content) && (
          <FloatCard title="今日学习总结" icon="📝" tone="blue">
            <div className="slh-summary-text">{summary.parentContent || summary.content}</div>
          </FloatCard>
        )}
      </aside>

      {/* 在线时长宝箱：时长进度条 + 三只小宝箱（达成点击领取；纯净学习模式隐藏）
          置于主容器内，拖动位置以主容器为基准，随容器居中/缩窄一起移动 */}
      <Modal
        open={assessOpen}
        onCancel={() => setAssessOpen(false)}
        footer={null}
        title="学习检测"
        width={560}
        destroyOnClose
      >
        <div className="slh-assess">
          <div className="slh-assess-label">先选择要检测的单元</div>
          {assessLoading ? (
            <div style={{ padding: '16px 0', textAlign: 'center' }}><Spin /></div>
          ) : assessUnits.length === 0 ? (
            <div className="slh-assess-empty">当前学科暂无可检测单元，请先在顶部切换学科或册别</div>
          ) : (
            <div className="slh-assess-units">
              <div className="slh-assess-units-head">
                <span>已选 {assessUnitIds.length} / {assessUnits.length} 个单元</span>
                <span className="slh-assess-units-actions">
                  <Button type="link" size="small" onClick={() => setAssessUnitIds(assessUnits.map((u) => u.id))}>全选</Button>
                  <Button type="link" size="small" onClick={() => setAssessUnitIds([])}>清空</Button>
                </span>
              </div>
              <Checkbox.Group
                value={assessUnitIds}
                onChange={(vals) => setAssessUnitIds(vals)}
                className="slh-assess-unit-grid"
              >
                {assessUnits.map((u) => (
                  <Checkbox key={u.id} value={u.id} className="slh-assess-unit-item">
                    <span className="slh-assess-unit-name">{u.name}</span>
                    <span className="slh-assess-unit-count">{u.questionCount} 题</span>
                  </Checkbox>
                ))}
              </Checkbox.Group>
            </div>
          )}
          <div className="slh-assess-modes">
            <button type="button" className="slh-assess-mode" disabled={assessUnitIds.length === 0} onClick={() => startAssess('detect')}>
              <span className="slh-assess-emoji">🎯</span>
              <span className="slh-assess-title">知识点检测</span>
              <span className="slh-assess-desc">自选题量与难度，快速定位薄弱知识点</span>
            </button>
            <button type="button" className="slh-assess-mode diagnose" disabled={assessUnitIds.length === 0} onClick={() => startAssess('diagnose')}>
              <span className="slh-assess-emoji">🩺</span>
              <span className="slh-assess-title">学习诊断</span>
              <span className="slh-assess-desc">按系统设置出 24 题，生成可打印家长报告</span>
            </button>
          </div>
        </div>
      </Modal>

      {!pureMode && <OnlineChestFloat />}

      {/* ---- 今日任务抽屉 ---- */}
      <Drawer
        title="今日任务"
        placement="right"
        width={380}
        open={taskOpen}
        onClose={() => setTaskOpen(false)}
      >
        {tasks.length === 0 && (
          <div className="slh-task-empty">今日暂无任务，自由研习吧</div>
        )}
        {tasks.map((t) => (
          <div key={t.id} className="slh-task-item">
            <IconTile emoji={t.status === 'completed' ? '✅' : '📋'} tone={t.status === 'completed' ? 'green' : 'blue'} size="xs" round />
            <span className={`slh-task-label ${t.status === 'completed' ? 'is-done' : ''}`}>
              {t.taskContent || '今日任务'}
            </span>
            {t.status !== 'completed' && (
              <Button size="small" loading={completingTaskId === t.id} onClick={() => handleCompleteTask(t)}>完成</Button>
            )}
          </div>
        ))}
      </Drawer>
    </div>
  );
}
