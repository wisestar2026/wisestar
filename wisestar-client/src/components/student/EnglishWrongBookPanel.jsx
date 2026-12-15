/**
 * EnglishWrongBookPanel.jsx - 英语错题列表（学员端可复用）
 *
 * 功能:
 *   1. 只收录阅读理解、完形填空、单元练习三类交卷错题，按单元分组
 *   2. 单词 / 句式 / 语法练习的错题走「智能复习」，不进入错题本
 *   3. 「消灭错题」打开页内做题弹层，答对即消灭当前题
 *
 * 数据源: GET /api/english/student/wrong-questions（列表，只返回阅读/完形/单元练习错题）
 *         GET /api/english/student/wrong-question（单题详情，重做用）
 *         POST /api/english/student/wrong/redo（答对消灭）
 *
 * 被谁引用:
 *   - EnglishReviewPage（「我的错题本」页签，传入 items 复用已加载数据）
 *   - WrongBookPage（英语学科下的 /student/wrong，自行拉取）
 */

import { useCallback, useEffect, useMemo, useState } from 'react';
import { Empty, Tag } from 'antd';
import useStudentStore from '../../stores/useStudentStore';
import QuestionPreview from '../practice/QuestionPreview';
import { WrongStats } from './WrongBookCharts';
import WrongDrillModal from '../../pages/student/WrongDrillModal';
import { groupBy, typeLabel } from '../../utils/wrongBook';
import {
  getEnglishWrongQuestions,
  getEnglishWrongQuestion,
  redoEnglishWrong,
} from '../../api/englishStudent';

/** 英语错题消灭不增补提高题（提高题数据源为数学专用），显式返回 null */
const noopHarder = async () => null;

/** 单元分组键 */
function unitOf(item) {
  return item.unit || item.chapter || '未分单元';
}

/** 顶部统计：按单元 / 按题型（题数口径，与数学错题本一致） */
function buildEnglishWrongStats(list) {
  const typeStats = groupBy(list, (item) => typeLabel(item.questionType))
    .map(([name, items]) => ({ key: name, name, count: items.length }))
    .sort((a, b) => b.count - a.count);
  const unitStats = groupBy(list, unitOf)
    .map(([name, items]) => ({ key: name, name, count: items.length }))
    .sort((a, b) => b.count - a.count);
  return { typeStats, unitStats };
}

/**
 * @param {Object} props
 * @param {Array} [props.items] 外部已加载的错题列表；不传则组件自行请求
 * @param {Function} [props.onEliminated] 消灭一道错题后的回调
 * @param {string} [props.emptyText] 空态文案
 */
export default function EnglishWrongBookPanel({ items, onEliminated, emptyText = '暂无错题，继续加油' }) {
  const version = useStudentStore((s) => s.version);
  const grade = useStudentStore((s) => s.grade);
  const term = useStudentStore((s) => s.term);
  const [list, setList] = useState(items || []);
  const [drillItem, setDrillItem] = useState(null);

  const stats = useMemo(() => buildEnglishWrongStats(list), [list]);

  const load = useCallback(() => {
    getEnglishWrongQuestions({ limit: 200, version, grade, term })
      .then((res) => setList(res?.data || []))
      .catch(() => setList([]));
  }, [version, grade, term]);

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
        legend={stats.typeStats}
        bars={[
          { title: '按题型划分的错题数据', items: stats.typeStats },
          { title: '按单元划分的错题数据', items: stats.unitStats },
        ]}
      />

      {groupBy(list, unitOf).map(([unit, unitItems]) => (
        <div className="eng-rv-wrong-group" key={unit}>
          <div className="eng-rv-wrong-head">
            <span className="eng-rv-wrong-unit">{unit}</span>
            <span className="eng-rv-wrong-count">错题 {unitItems.length} 道</span>
          </div>

          {unitItems.map((w) => (
            <div className="eng-wrong-item" key={w.questionId}>
              <div className="eng-wrong-head">
                <Tag color="blue">{typeLabel(w.questionType)}</Tag>
                {w.knowledgePoint && <span className="eng-wrong-type">{w.knowledgePoint}</span>}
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
