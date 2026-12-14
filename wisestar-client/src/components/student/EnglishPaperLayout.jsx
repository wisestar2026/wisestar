/**
 * EnglishPaperLayout.jsx - 初中英语单元测评「整卷」版式
 *
 * 特点：
 *   1. 一次只展示一个大题（section），通过「上一大题 / 下一大题」翻页。
 *   2. 大题内全部小题连续排列，不做小题级翻页。
 *   3. 右侧答题卡按题型分组，点击直接切换大题。
 *   4. 汉译英在英文骨架的横线上逐词作答。
 *
 * 数据来源：POST /english/student/unit-paper/paper 返回的 sections。
 */
import { useEffect, useMemo, useRef, useState } from 'react';
import { Button, Input, Tag } from 'antd';
import QuestionCard from '../practice/QuestionCard';
import './EnglishPaperLayout.css';

const INSTRUCTIONS = {
  pronunciation: '找出画线部分读音与其他三个不同的选项。',
  wordform: '用括号内所给词的适当形式填空。',
  rewrite: '根据括号内的要求完成句子。',
  translation: '根据汉语意思补全句子。',
  wordbank: '从方框中选择合适的词填空。',
};

function sectionBaseTitle(section) {
  return String(section?.title || '').replace(/（第\s*\d+\s*大题）\s*$/, '').trim();
}

function sectionRange(section) {
  const list = section?.questions || [];
  if (!list.length) return '';
  return `${list[0].questionOrder}-${list[list.length - 1].questionOrder}`;
}

function isAnsweredValue(value) {
  return value != null && (
    (value.type === 'option' && !!value.optionId)
    || (value.type === 'options' && value.optionIds?.length > 0)
    || (value.type === 'text' && !!String(value.text || '').trim())
  );
}

/** 汉译英：中文提示 + 英文骨架，空位直接变成横线输入框 */
function TranslationQuestion({ question, index, total, value, onChange }) {
  const title = String(question?.schema?.title || '');
  const lines = title.split('\n');
  const zh = lines[0] || '';
  const en = lines.slice(1).join('\n');
  const parts = en.split(/(_{3,})/g);
  const blankTotal = parts.filter((part) => /^_{3,}$/.test(part)).length;
  const raw = value?.type === 'text' ? String(value.text || '') : '';
  const values = raw.split('|');

  const updateBlank = (blankIndex, text) => {
    const arr = Array(blankTotal).fill('');
    values.forEach((v, i) => { if (i < blankTotal) arr[i] = v; });
    arr[blankIndex] = text;
    onChange?.(question.id, { type: 'text', text: arr.join('|') });
  };

  let cursor = 0;
  return (
    <div className="engp-translation">
      <div className="engp-trans-meta">
        <Tag color="blue">汉译英</Tag>
        <span>第 {index} / {total} 题</span>
      </div>
      {zh && <div className="engp-trans-zh">{zh}</div>}
      <div className="engp-trans-en">
        {parts.map((part, partIndex) => {
          if (/^_{3,}$/.test(part)) {
            const blankIndex = cursor;
            cursor += 1;
            return (
              <input
                key={`blank-${partIndex}`}
                className="engp-inline-blank"
                value={values[blankIndex] || ''}
                onChange={(e) => updateBlank(blankIndex, e.target.value)}
                aria-label={`第 ${blankIndex + 1} 个空`}
                autoComplete="off"
                spellCheck={false}
              />
            );
          }
          return <span key={`text-${partIndex}`}>{part}</span>;
        })}
      </div>
    </div>
  );
}

export default function EnglishPaperLayout({
  sections = [],
  answers = {},
  onChange,
  answeredCount = 0,
  total = 0,
  submitting = false,
  onSubmit,
}) {
  const [activeIndex, setActiveIndex] = useState(0);
  const topRef = useRef(null);

  useEffect(() => {
    if (activeIndex > sections.length - 1) {
      setActiveIndex(0);
    }
  }, [sections, activeIndex]);

  // 按题型分组答题卡：同一 kind 的 2 道大题归到一组
  const groups = useMemo(() => {
    const result = [];
    sections.forEach((section) => {
      const last = result[result.length - 1];
      if (last && last.kind === section.kind) {
        last.sections.push(section);
      } else {
        result.push({ kind: section.kind, title: sectionBaseTitle(section), sections: [section] });
      }
    });
    return result;
  }, [sections]);

  const activeSection = sections[activeIndex];
  const isFirst = activeIndex <= 0;
  const isLast = activeIndex >= sections.length - 1;

  const goTo = (index) => {
    if (index < 0 || index >= sections.length) return;
    setActiveIndex(index);
    requestAnimationFrame(() => {
      topRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    });
  };

  const renderWordBank = (section) => {
    const words = section.wordBank || [];
    if (!words.length) return null;
    return (
      <div className="engp-wordbank">
        <span className="engp-wordbank-label">词库</span>
        <div className="engp-wordbank-list">
          {words.map((word) => (
            <span key={word} className="engp-word-chip">{word}</span>
          ))}
        </div>
      </div>
    );
  };

  const renderPassageInputs = (section) => (
    <div className="engp-blank-grid">
      {(section.questions || []).map((q) => {
        const value = answers[q.id];
        const text = value?.type === 'text' ? String(value.text || '') : '';
        return (
          <label className="engp-blank-row" key={q.id}>
            <span className="engp-blank-no">{q.questionOrder}</span>
            <Input
              value={text}
              onChange={(e) => onChange?.(q.id, { type: 'text', text: e.target.value })}
              placeholder="填入一个词"
              size="large"
            />
          </label>
        );
      })}
    </div>
  );

  const renderQuestion = (q, section) => {
    if (section.kind === 'translation') {
      return (
        <TranslationQuestion
          question={q}
          index={q.questionOrder}
          total={total}
          value={answers[q.id]}
          onChange={onChange}
        />
      );
    }
    return (
      <QuestionCard
        question={{ ...q, template: q.schema }}
        index={q.questionOrder}
        total={total}
        value={answers[q.id]}
        onChange={(v) => onChange?.(q.id, v)}
        judgeMode={false}
        showKeyboard={false}
        compact
        wordFill
      />
    );
  };

  return (
    <div className="engp-shell" ref={topRef}>
      <div className="engp-main">
        <div className="engp-paper quiz-stage">
          {activeSection && (
            <section
              key={activeSection.sectionKey}
              className="engp-section"
              data-section-key={activeSection.sectionKey}
            >
              <div className="engp-section-head">
                <h3 className="engp-section-title">
                  {activeSection.title}
                  <span className="engp-section-range">{sectionRange(activeSection)}</span>
                </h3>
                <p className="engp-section-instruction">
                  {activeSection.instruction || INSTRUCTIONS[activeSection.kind] || ''}
                </p>
              </div>

              {renderWordBank(activeSection)}

              {activeSection.kind === 'wordbank' && activeSection.passage && (
                <div className="engp-passage">
                  {activeSection.passageTitle && (
                    <div className="engp-passage-title">{activeSection.passageTitle}</div>
                  )}
                  <p className="engp-passage-text">{activeSection.passage}</p>
                </div>
              )}

              {activeSection.kind === 'wordbank' && activeSection.passage ? (
                renderPassageInputs(activeSection)
              ) : (
                <div className="engp-questions">
                  {(activeSection.questions || []).map((q) => (
                    <div
                      key={q.id}
                      className={`engp-question${activeSection.kind === 'rewrite' ? ' engp-question--rewrite' : ''}`}
                      data-question-key={q.id}
                    >
                      {renderQuestion(q, activeSection)}
                    </div>
                  ))}
                </div>
              )}
            </section>
          )}

          <div className="engp-section-nav">
            <Button size="large" disabled={isFirst} onClick={() => goTo(activeIndex - 1)}>
              上一大题
            </Button>
            <span className="engp-section-nav-meta">
              第 {activeIndex + 1} / {sections.length} 个大题
            </span>
            <Button type="primary" size="large" disabled={isLast} onClick={() => goTo(activeIndex + 1)}>
              下一大题
            </Button>
          </div>
        </div>
      </div>

      <aside className="engp-rail">
        <div className="engp-rail-title">答题卡</div>
        <div className="engp-rail-meta">已完成 {answeredCount} / {total}</div>
        <div className="engp-rail-groups">
          {groups.map((group) => (
            <div className="engp-rail-group" key={group.kind}>
              <div className="engp-rail-group-title">{group.title}</div>
              {group.sections.map((section) => {
                const done = (section.questions || []).filter((q) => isAnsweredValue(answers[q.id])).length;
                const count = (section.questions || []).length;
                const sectionIndex = sections.findIndex((item) => item.sectionKey === section.sectionKey);
                return (
                  <button
                    key={section.sectionKey}
                    type="button"
                    className={`engp-rail-row${activeSection?.sectionKey === section.sectionKey ? ' is-active' : ''}${done === count && count > 0 ? ' is-done' : ''}`}
                    onClick={() => goTo(sectionIndex)}
                  >
                    <span className="engp-rail-range">{sectionRange(section)}</span>
                    <span className="engp-rail-progress">{done}/{count}</span>
                  </button>
                );
              })}
            </div>
          ))}
        </div>
        <div className="engp-legend">
          <span><i className="engp-dot" />未答</span>
          <span><i className="engp-dot is-done" />已答</span>
          <span><i className="engp-dot is-active" />当前</span>
        </div>
        <Button
          className="engp-submit"
          type="primary"
          size="large"
          block
          loading={submitting}
          onClick={onSubmit}
        >
          交卷查看结果
        </Button>
      </aside>
    </div>
  );
}
