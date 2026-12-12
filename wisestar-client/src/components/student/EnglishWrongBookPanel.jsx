/**
 * EnglishWrongBookPanel.jsx - 英语错题列表（学员端可复用）
 *
 * 功能:
 *   1. 顶层按「单词 / 句式」两大板块划分，板块内再按单元分组，直接展示该单元做错的单词 / 句式题
 *   2. 每个知识点卡片显示加权熟悉度与「还差哪几类题型」，学完全部衍生题才彻底移出错题本
 *   3. 「消灭错题」打开页内做题弹层，答对即消灭当前题；知识点未走全题型时仍会保留提示
 *   4. 其他模块（语法 / 阅读 / 完形）归入「其他错题」板块，保证旧数据不丢
 *
 * 数据源: GET /api/english/student/wrong-questions（列表，含 module/unit/sourceId/coverageRate）
 *         GET /api/english/student/wrong-question（单题详情，重做用）
 *         POST /api/english/student/wrong/redo（答对消灭）
 *
 * 被谁引用:
 *   - EnglishReviewPage（「我的错题本」页签，传入 items 复用已加载数据）
 *   - WrongBookPage（英语学科下的 /student/wrong，自行拉取）
 */

import { useCallback, useEffect, useMemo, useState } from 'react';
import { Empty, Tag } from 'antd';
import QuestionPreview from '../practice/QuestionPreview';
import { WrongStats } from './WrongBookCharts';
import WrongDrillModal from '../../pages/student/WrongDrillModal';
import { groupBy, typeLabel, angleLabel } from '../../utils/wrongBook';
import {
  getEnglishWrongQuestions,
  getEnglishWrongQuestion,
  redoEnglishWrong,
} from '../../api/englishStudent';

/** 英语错题消灭不增补提高题（提高题数据源为数学专用），显式返回 null */
const noopHarder = async () => null;

/** 板块顺序：单词 → 句式 → 其他 */
const BOARDS = [
  { key: 'word', title: '单词错题', emptyText: '暂无单词错题' },
  { key: 'sentence', title: '句式错题', emptyText: '暂无句式错题' },
  { key: 'other', title: '其他错题', emptyText: '暂无其他错题' },
];

/** 题目归属板块：语法 / 阅读 / 完形等统一进「其他」 */
function boardKeyOf(item) {
  if (item.module === 'word') return 'word';
  if (item.module === 'sentence') return 'sentence';
  return 'other';
}

/** 单元分组键 */
function unitOf(item) {
  return item.unit || item.chapter || '未分单元';
}

/** 知识点分组：同一单词 / 句式的多道错题聚到一张卡片下 */
function sourceKeyOf(item) {
  return item.sourceId || `__q__${item.questionId}`;
}

/** 是否展示覆盖度（仅单词 / 句式知识点有必做题口径） */
function hasCoverage(item) {
  return (item.module === 'word' || item.module === 'sentence') && item.coverageRate != null;
}

/** 顶部统计：按板块 / 按单元（题数口径，与数学错题本一致） */
function buildEnglishWrongStats(list) {
  const boardStats = groupBy(list, boardKeyOf)
    .map(([key, items]) => ({
      key,
      name: BOARDS.find((b) => b.key === key)?.title || key,
      count: items.length,
    }));
  const unitStats = groupBy(list, unitOf)
    .map(([name, items]) => ({ key: name, name, count: items.length }))
    .sort((a, b) => b.count - a.count);
  return { boardStats, unitStats };
}

/**
 * @param {Object} props
 * @param {Array} [props.items] 外部已加载的错题列表；不传则组件自行请求
 * @param {Function} [props.onEliminated] 消灭一道错题后的回调
 * @param {string} [props.emptyText] 空态文案
 */
export default function EnglishWrongBookPanel({ items, onEliminated, emptyText = '暂无错题，继续加油' }) {
  const [list, setList] = useState(items || []);
  const [drillItem, setDrillItem] = useState(null);

  const stats = useMemo(() => buildEnglishWrongStats(list), [list]);
  const boards = useMemo(() => BOARDS.map((board) => ({
    ...board,
    items: list.filter((item) => boardKeyOf(item) === board.key),
  })).filter((board) => board.items.length > 0), [list]);

  const load = useCallback(() => {
    getEnglishWrongQuestions({ limit: 200 })
      .then((res) => setList(res?.data || []))
      .catch(() => setList([]));
  }, []);

  useEffect(() => {
    if (items) {
      setList(items);
    } else {
      load();
    }
  }, [items, load]);

  const fetchWrongQuestion = useCallback(async (item) => {
    const res = await getEnglishWrongQuestion({ questionId: item.questionId });
    return res?.data;
  }, []);

  const handleEliminated = useCallback(() => {
    setDrillItem(null);
    if (!items) load();
    onEliminated?.();
  }, [items, load, onEliminated]);

  if (list.length === 0) {
    return <Empty description={emptyText} image={Empty.PRESENTED_IMAGE_SIMPLE} />;
  }

  return (
    <>
      <WrongStats
        className="wrong-stats--eng"
        total={list.length}
        legend={stats.boardStats}
        bars={[
          { title: '按板块划分的错题数据', items: stats.boardStats },
          { title: '按单元划分的错题数据', items: stats.unitStats },
        ]}
      />

      {boards.map((board) => (
        <section className="eng-wrong-board" key={board.key}>
          <div className="eng-wrong-board-head">
            <span className="eng-wrong-board-title">{board.title}</span>
            <span className="eng-wrong-board-count">{board.items.length} 道</span>
            {board.key !== 'other' && (
              <span className="eng-wrong-board-tip">学完该知识点的全部题型后自动移出错题本</span>
            )}
          </div>

          {groupBy(board.items, unitOf).map(([unit, unitItems]) => (
            <div className="eng-rv-wrong-group" key={`${board.key}-${unit}`}>
              <div className="eng-rv-wrong-head">
                <span className="eng-rv-wrong-unit">{unit}</span>
                <span className="eng-rv-wrong-count">错题 {unitItems.length} 道</span>
              </div>

              {groupBy(unitItems, sourceKeyOf).map(([sourceKey, group]) => {
                const head = group[0];
                const remaining = head.remainingAngles || [];
                return (
                  <div className="eng-wrong-knowledge" key={`${unit}-${sourceKey}`}>
                    <div className="eng-wrong-knowledge-head">
                      <Tag color="blue">{head.knowledgePoint || typeLabel(head.questionType)}</Tag>
                      {hasCoverage(head) && (
                        <span className="eng-wrong-coverage">熟悉度 {head.coverageRate}%</span>
                      )}
                      {hasCoverage(head) && head.fullyMastered && <Tag color="green">已掌握</Tag>}
                      {hasCoverage(head) && !head.fullyMastered && head.remainingCount > 0 && (
                        <span className="eng-wrong-remaining">还差 {head.remainingCount} 类题型</span>
                      )}
                    </div>

                    {remaining.length > 0 && (
                      <div className="eng-wrong-remaining-list">
                        待完成：{remaining.map((angle) => angleLabel(angle)).join(' / ')}
                      </div>
                    )}

                    {group.map((w) => (
                      <div className="eng-wrong-item" key={w.questionId}>
                        <div className="eng-wrong-head">
                          <span className="eng-wrong-type">{typeLabel(w.questionType)}</span>
                          <span className="eng-wrong-times">做错 {(w.wrongCount || 1)} 次</span>
                          <span style={{ marginLeft: 'auto' }}>
                            <button type="button" className="eng-btn-eliminate eng-btn" onClick={() => setDrillItem(w)}>
                              消灭错题
                            </button>
                          </span>
                        </div>
                        <QuestionPreview question={w.question} />
                      </div>
                    ))}
                  </div>
                );
              })}
            </div>
          ))}
        </section>
      ))}

      <WrongDrillModal
        open={Boolean(drillItem)}
        mode="single"
        originals={drillItem ? [drillItem] : []}
        onClose={() => setDrillItem(null)}
        onEliminated={handleEliminated}
        fetchOriginal={fetchWrongQuestion}
        redoQuestion={redoEnglishWrong}
        fetchHarder={noopHarder}
      />
    </>
  );
}
