/**
 * QuestionCard.jsx - 练习单题渲染组件（一题一屏核心）
 *
 * 功能:
 *   1. 渲染题干 + 配图 + 题型/难度标签
 *   2. 按题型渲染交互控件:
 *      - 单选/判断 (Radio/Judge): 大按钮式单选
 *      - 多选 (Checkbox): 大按钮式多选（可连续勾选多个）
 *      - 单项填空 (FillBlank): 单输入框
 *      - 多项填空 (MultipleBlank): 多个输入框（空位数 = 标准答案按 | 拆分的空位数），
 *        答案按空位顺序以 | 拼接后判分（与后端 AnswerJudgeUtil 语义一致）
 *   3. 两步作答交互（专项刷题/随机练习）:
 *      第一步「作答」: 选择/修改答案（多选可累积），不判题、不锁定
 *      第二步「确认提交」: 点击确认按钮后判题，锁定答案，显示对错/正确答案/解析
 *   4. 套卷模拟模式: 只记录答案，无确认按钮，交卷后统一判分
 *
 * 被谁引用: PracticeSessionPage（练习答题页，一题一屏渲染）
 *
 * Props:
 *   question: Object  - 当前题目（TemplateView，含 template.attribute/children）
 *   index: number     - 题号（从 1 开始，展示用）
 *   total: number     - 总题数（展示用）
 *   value: Object     - 当前已选答案:
 *      单选/判断: { type: 'option', optionId }
 *      多选:      { type: 'options', optionIds: [] }
 *      填空/文本: { type: 'text', text }（多项填空的 text 为各空位答案以 | 拼接）
 *   onChange: (value) => void - 答案变化回调
 *   confirmed: Object   - 已确认判题结果缓存 { [questionId]: {correct, correctAnswers} }
 *   onConfirm: () => void - 确认提交回调（点击「确认提交」按钮触发判题）
 *   judgeMode: boolean - 是否需要确认判题（true=专项/随机，false=套卷）
 *   showKeyboard: boolean - 是否启用独立可收起虚拟键盘（默认 true；无文本输入时不渲染）
 *   keyboardDefaultTab: 'symbol'|'letter'|'zh' - 键盘默认页签（数学默认 symbol，英语可传 letter）
 *
 * 专注力交互要点（对齐路线图 5.2/5.4）:
 *   - 大按钮式选项，悬停/选中高亮
 *   - 多选可连续勾选，确认提交后才判题（避免误触立即出答案打断思路）
 *   - 确认后正确绿/错误红 + 正确答案高亮 + 解析
 *   - 全屏聚焦，单题一屏
 */

import { useRef } from 'react';
import { Typography, Tag, Button, Space, Input, Image } from 'antd';
import {
  CheckCircleOutlined, CloseCircleOutlined,
} from '@ant-design/icons';
import { formatCorrectAnswers } from '../../utils/practiceHelpers';
import { isStdCycle } from '../../utils/cycleDecimal';
import RichContent from '../common/RichContent';
import CycleDecimalInput from '../common/CycleDecimalInput';
import VirtualKeyboard from '../common/VirtualKeyboard';
import './QuestionCard.css';

const { Title, Text, Paragraph } = Typography;

// 题型中文映射（与 practiceHelpers / questionTypes 保持一致）
const TYPE_LABELS = {
  Radio: '单选题', Checkbox: '多选题', Select: '下拉题',
  FillBlank: '单项填空', Text: '多行文本', Textarea: '多行文本', Score: '评分题',
  Remark: '备注说明', Judge: '判断题', MultipleBlank: '多项填空',
};

// 难度映射
const DIFFICULTY_LABELS = {
  easy: ['简单', 'green'], medium: ['中等', 'orange'], hard: ['困难', 'red'],
  D1: ['入门', 'green'], D2: ['基础', 'cyan'], D3: ['提高', 'blue'], D4: ['进阶', 'orange'], D5: ['挑战', 'red'],
};

export default function QuestionCard({
  question, index, total, value, onChange, confirmed, onConfirm, judgeMode,
  showKeyboard = true, keyboardDefaultTab = 'symbol', compact = false, wordFill = false,
}) {
  // 题目 schema（template 内嵌问卷 JSON）
  const schema = question?.template || {};
  const attr = schema.attribute || {};
  const children = schema.children || [];
  const qtype = question?.questionType;

  // 选项区整块图片（"四个选项是一张图"的题目）：设置后选项文本通常为 A/B/C/D 字母
  const optionImage = attr.examOptionImage || '';

  // 语音辨析画线：optionUnderlines 与选项一一对应，命中部分加下划线
  const renderOptionTitle = (opt, optionIndex) => {
    const marks = question?.optionUnderlines;
    const mark = Array.isArray(marks) ? marks[optionIndex] : '';
    const text = String(opt.title || '');
    if (!mark || !text) {
      return <RichContent text={opt.title} />;
    }
    const pos = text.toLowerCase().indexOf(String(mark).toLowerCase());
    if (pos < 0) {
      return <RichContent text={opt.title} />;
    }
    return (
      <span>
        {text.slice(0, pos)}
        <u>{text.slice(pos, pos + String(mark).length)}</u>
        {text.slice(pos + String(mark).length)}
      </span>
    );
  };

  // 当前题判题结果（已确认的题存在，用于展示对错）
  const result = confirmed?.[question?.id];

  // 是否已锁定（确认提交后锁定不可改；回看只读）
  const locked = judgeMode && !!result && result.correct !== undefined;

  // 当前是否已选答案（确认按钮可用性依据）
  const hasValue = value != null && (
    (value.type === 'option' && !!value.optionId)
    || (value.type === 'options' && value.optionIds?.length > 0)
    || (value.type === 'text' && !!String(value.text || '').trim())
  );

  // ---- 选项样式 ----
  // 已确认时: 正确绿/错选红三态；未判分(null)仅选中高亮；未确认时: 仅选中高亮
  const optionStyle = (opt, selected) => {
    let border = selected ? '2px solid #1677ff' : '1px solid #d9d9d9';
    let bg = selected ? '#e6f4ff' : '#fff';
    if (judgeMode && result && result.correct !== null) {
      const optTitle = opt.title || '';
      const isCorrectOpt = result.correctAnswers.includes(optTitle);
      const isSelected = selected;
      if (isCorrectOpt) {
        // 正确答案恒绿（无论是否选中）
        border = '2px solid #52c41a';
        bg = '#f6ffed';
      } else if (isSelected) {
        // 选错的红
        border = '2px solid #ff4d4f';
        bg = '#fff2f0';
      }
    }
    return {
      border, background: bg, borderRadius: 12,
      padding: compact ? '10px 16px' : '14px 18px',
      cursor: locked ? 'default' : 'pointer',
      marginBottom: compact ? 8 : 12,
      minHeight: compact ? 46 : 54,
      display: 'flex', alignItems: 'center', gap: compact ? 10 : 14,
      fontSize: compact ? 16 : 18,
      transition: 'all .2s',
    };
  };

  // ---- 单选/判断选项点击（未锁定时可改选） ----
  const handleOptionClick = (opt) => {
    if (locked) return;
    onChange({ type: 'option', optionId: opt.id });
  };

  // ---- 多选选项点击（未锁定时可累积/取消勾选） ----
  const handleMultiClick = (opt) => {
    if (locked) return;
    const current = value?.type === 'options' ? [...value.optionIds] : [];
    const idx = current.indexOf(opt.id);
    if (idx >= 0) {
      current.splice(idx, 1);
    } else {
      current.push(opt.id);
    }
    onChange({ type: 'options', optionIds: current });
  };

  // ---- 填空/文本输入 ----
  const handleTextChange = (text) => {
    if (locked) return;
    onChange({ type: 'text', text });
  };

  // ---- 多项填空: 空位数与当前空位值 ----
  // 空位数优先取标准答案按 | 拆分的数量（题目编辑时空位必须与答案一致）；
  // 答案被剥离时回退到题干空位标记的数量（英语情景题用「_____」逐空展示，数学用 __①__ 编号），
  // 再回退到已填空位数 / 默认 2，保证练习端始终可作答且空位数量正确
  const stdAnswerRaw = String(attr.examCorrectAnswer || '');
  const stdParts = stdAnswerRaw ? stdAnswerRaw.split('|') : [];
  const titleText = String(schema.title || question?.name || '');
  // 选词填空：首行提示保持常规字重，英文句子行统一加粗（不依赖题干中的星号标记）
  const isWordCloze = titleText.startsWith('选词填空：');
  // 连词成句/语法变形：首行提示语保持常规字重，题目行沿用标题字重
  const isPlainHint = titleText.startsWith('连词成句，') || titleText.startsWith('选词填空，');
  const titleBlankCount = (titleText.match(/__[^_]+__/g) || []).length
    || (titleText.match(/_{3,}/g) || []).length;
  const attrBlankCount = Number(attr.blankCount) || 0;
  // 句子填空按答案单词数拆成多个输入框；英语题（wordFill）即使只有一个空位，
  // 也沿用同一套「透明边框 + 下划线」空位样式，保持英语填空视觉统一。
  const wordBlankCount = qtype === 'FillBlank' ? attrBlankCount : 0;
  const wordSlotCount = qtype === 'FillBlank'
    ? (wordBlankCount > 1 ? wordBlankCount : (wordFill ? 1 : 0))
    : 0;
  const hasWordSlots = wordSlotCount > 0;
  let displayTitleText = titleText;
  if (wordSlotCount > 1 && titleBlankCount === 1) {
    displayTitleText = titleText.replace(/_{3,}/, Array(wordSlotCount).fill('_____').join(' '));
  }
  // 题干自带「1.」这类序号时去掉，避免与题卡左侧题号重复。
  const indexPrefix = new RegExp(`^\\s*${index}\\s*[.．、]\\s*`);
  displayTitleText = displayTitleText.replace(indexPrefix, '');
  const hasDisplayTitle = displayTitleText.trim().length > 0;
  const blankCount = qtype === 'MultipleBlank'
    ? (stdParts.length > 0 ? stdParts.length
      : (attrBlankCount > 0 ? attrBlankCount
        : (titleBlankCount > 0 ? titleBlankCount
          : ((value?.type === 'text' && String(value.text || '').split('|').length > 0)
            ? String(value.text).split('|').length : 2))))
    : 0;
  const blankValues = qtype === 'MultipleBlank'
    ? (value?.type === 'text' ? String(value.text || '') : '').split('|')
    : [];
  const wordValues = Array.from({ length: wordSlotCount }, (_, i) => {
    const parts = value?.type === 'text' ? String(value.text || '').split(' ') : [];
    return parts[i] || '';
  });
  // 逐词空位以空格拼回整句，交给后端按单词序列判分
  const handleWordChange = (idx, text) => {
    if (locked) return;
    const arr = [...wordValues];
    arr[idx] = String(text);
    let last = arr.length - 1;
    while (last >= 0 && !arr[last]) last -= 1;
    onChange({ type: 'text', text: last < 0 ? '' : arr.slice(0, last + 1).join(' ') });
  };

  // 多项填空某个空位变更: 各空位按序拼成 "空1|空2|..." 存入 text（与后端判分分隔一致）
  const handleBlankChange = (idx, text) => {
    if (locked) return;
    const arr = Array(blankCount).fill('');
    blankValues.forEach((v, i) => { arr[i] = v || ''; });
    arr[idx] = text;
    onChange({ type: 'text', text: arr.join('|') });
  };

  // ---- 虚拟键盘: 在指定输入框光标处插入符号 / 退格 ----
  const fillInputRef = useRef(null); // 单项填空原生 input
  const blankInputRefs = useRef([]); // 多项填空各空位原生 input
  const activeBlankRef = useRef(0); // 多项填空最近聚焦的空位下标
  const textAreaRef = useRef(null); // 多行文本原生 textarea

  // 当前可输入的文本目标（虚拟键盘的插入/退格对象）；无文本输入时返回 null
  const resolveTextTarget = () => {
    if (qtype === 'MultipleBlank') {
      const i = activeBlankRef.current || 0;
      if (isStdCycle(stdParts[i])) return null; // 循环小数空位走专用输入器
      return {
        el: blankInputRefs.current[i],
        current: blankValues[i] || '',
        apply: (v) => handleBlankChange(i, v),
      };
    }
    if (qtype === 'FillBlank') {
      if (!hasWordSlots && isStdCycle(stdParts[0])) return null;
      if (hasWordSlots) {
        const i = activeBlankRef.current || 0;
        return {
          el: blankInputRefs.current[i],
          current: wordValues[i] || '',
          apply: (v) => handleWordChange(i, v),
        };
      }
      return {
        el: fillInputRef.current,
        current: value?.type === 'text' ? value.text : '',
        apply: handleTextChange,
      };
    }
    if (qtype === 'Text' || qtype === 'Textarea') {
      return {
        el: textAreaRef.current,
        current: value?.type === 'text' ? value.text : '',
        apply: handleTextChange,
      };
    }
    return null;
  };

  // 在原生输入框的当前光标处插入字符串，并回填光标位置
  const insertSymbolInto = (el, current, symbol, apply) => {
    if (locked) return;
    const text = String(current == null ? '' : current);
    const start = typeof el?.selectionStart === 'number' ? el.selectionStart : text.length;
    const end = typeof el?.selectionEnd === 'number' ? el.selectionEnd : text.length;
    apply(text.slice(0, start) + symbol + text.slice(end));
    const pos = start + symbol.length;
    requestAnimationFrame(() => {
      if (!el) return;
      try {
        el.focus();
        el.setSelectionRange(pos, pos);
      } catch {
        // 忽略不支持 setSelectionRange 的场景
      }
    });
  };

  // 虚拟键盘: 插入一个键
  const handleKeyPick = (key) => {
    const target = resolveTextTarget();
    if (!target) return;
    insertSymbolInto(target.el, target.current, key, target.apply);
  };

  // 虚拟键盘: 退格（有选区删除选区，否则删除光标前一个字符）
  const handleKeyDelete = () => {
    if (locked) return;
    const target = resolveTextTarget();
    if (!target) return;
    const el = target.el;
    const text = String(target.current == null ? '' : target.current);
    const start = typeof el?.selectionStart === 'number' ? el.selectionStart : text.length;
    const end = typeof el?.selectionEnd === 'number' ? el.selectionEnd : text.length;
    if (start === 0 && end === 0) return;
    const nextStart = start === end ? start - 1 : start;
    target.apply(text.slice(0, nextStart) + text.slice(end));
    requestAnimationFrame(() => {
      if (!el) return;
      try {
        el.focus();
        el.setSelectionRange(nextStart, nextStart);
      } catch {
        // 忽略不支持 setSelectionRange 的场景
      }
    });
  };

  // 是否展示虚拟键盘（存在可输入的文本空位且未锁定）
  const keyboardUsable = showKeyboard && !locked && (
    (qtype === 'FillBlank' && (hasWordSlots || !isStdCycle(stdParts[0])))
    || qtype === 'Text'
    || qtype === 'Textarea'
    || (qtype === 'MultipleBlank'
      && Array.from({ length: blankCount }).some((_, i) => !isStdCycle(stdParts[i])))
  );

  return (
    <div style={{ maxWidth: 1000, margin: '0 auto' }}>
      {/* ---- 题号 + 题型 + 难度 ---- */}
      <Space style={{ marginBottom: 18 }}>
        <Tag color="blue">{TYPE_LABELS[qtype] || qtype}</Tag>
        {(() => {
          const d = DIFFICULTY_LABELS[question?.difficulty || attr.difficulty];
          return d ? <Tag color={d[1]}>{d[0]}</Tag> : null;
        })()}
        <Text type="secondary">第 {index} / {total} 题</Text>
      </Space>

      {/* ---- 题干（自带题号且已由左侧题号展示的，不再重复渲染） ---- */}
      {hasDisplayTitle && (
      <Title level={4} style={{ marginTop: 0, marginBottom: attr.examImages?.length ? 16 : 20, lineHeight: 1.8, fontSize: 20, fontWeight: isWordCloze ? 400 : undefined }}>
        <span style={{ display: 'flex', gap: 6, alignItems: 'flex-start' }}>
          <span style={{ flex: 'none' }}>{index}.</span>
          <span style={{ flex: 1, minWidth: 0 }}>
            {isWordCloze ? (
              <>
                <RichContent text={displayTitleText.split('\n')[0]} />
                <div style={{ fontWeight: 700 }}>
                  <RichContent text={displayTitleText.split('\n').slice(1).join('\n')} />
                </div>
              </>
            ) : isPlainHint ? (
              <>
                <div style={{ fontWeight: 400 }}>
                  <RichContent text={displayTitleText.split('\n')[0]} />
                </div>
                <div>
                  <RichContent text={displayTitleText.split('\n').slice(1).join('\n')} />
                </div>
              </>
            ) : (
              <RichContent text={displayTitleText} />
            )}
          </span>
        </span>
      </Title>
      )}

      {/* 配图（如有） */}
      {attr.examImages?.length > 0 && (
        <div style={{ marginBottom: 16 }}>
          {attr.examImages.map((img, i) => (
            <Image key={i} src={img} alt="题目配图" style={{ maxWidth: 480, marginBottom: 8 }} />
          ))}
        </div>
      )}

      {/* ---- 选项区 ---- */}
      {(qtype === 'Radio' || qtype === 'Judge' || qtype === 'Select') && (
        <div>
          {optionImage && (
            <div style={{ marginBottom: 12 }}>
              <Image src={optionImage} alt="选项图" style={{ maxWidth: '100%' }} />
            </div>
          )}
          {children.map((opt, optIndex) => {
            const selected = value?.type === 'option' && value.optionId === opt.id;
            return (
              <div key={opt.id} style={optionStyle(opt, selected)} onClick={() => handleOptionClick(opt)}>
                {judgeMode && result && result.correct !== null && (
                  <>
                    {result.correctAnswers.includes(opt.title) && <CheckCircleOutlined style={{ color: '#52c41a' }} />}
                    {selected && !result.correctAnswers.includes(opt.title) && <CloseCircleOutlined style={{ color: '#ff4d4f' }} />}
                  </>
                )}
                <span>{renderOptionTitle(opt, optIndex)}</span>
              </div>
            );
          })}
        </div>
      )}

      {(qtype === 'Checkbox') && (
        <div>
          {optionImage && (
            <div style={{ marginBottom: 12 }}>
              <Image src={optionImage} alt="选项图" style={{ maxWidth: '100%' }} />
            </div>
          )}
          {children.map((opt, optIndex) => {
            const selected = value?.type === 'options' && value.optionIds.includes(opt.id);
            return (
              <div key={opt.id} style={optionStyle(opt, selected)} onClick={() => handleMultiClick(opt)}>
                {judgeMode && result && result.correct !== null && (
                  <>
                    {result.correctAnswers.includes(opt.title) && <CheckCircleOutlined style={{ color: '#52c41a' }} />}
                    {selected && !result.correctAnswers.includes(opt.title) && <CloseCircleOutlined style={{ color: '#ff4d4f' }} />}
                  </>
                )}
                <span>{renderOptionTitle(opt, optIndex)}</span>
              </div>
            );
          })}
        </div>
      )}

      {(qtype === 'MultipleBlank') && (
        <div>
          {Array.from({ length: blankCount }).map((_, i) => {
            // 判题后逐空命中标记（1 对 / 0 错 / undefined 未判）
            const hit = locked ? result?.blankHits?.[i] : undefined;
            const inputStyle = hit === 1
              ? { borderColor: '#52c41a', background: '#f6ffed' }
              : hit === 0
                ? { borderColor: '#ff4d4f', background: '#fff2f0' }
                : undefined;
            // 标准答案为 STD 循环小数时，该空位改用循环点输入器（答案存 STD，判题数学等价）
            const cycleBlank = isStdCycle(stdParts[i]);
            return (
              <div key={i} style={{ marginBottom: 12 }}>
                {cycleBlank ? (
                  <div style={hit != null ? { padding: 8, borderRadius: 8, border: `1px solid ${hit === 1 ? '#52c41a' : '#ff4d4f'}`, background: hit === 1 ? '#f6ffed' : '#fff2f0' } : undefined}>
                    <div style={{ color: '#999', fontSize: 13, marginBottom: 4 }}>空位 {i + 1}（循环小数）</div>
                    <CycleDecimalInput
                      value={blankValues[i] || ''}
                      onChange={(text) => handleBlankChange(i, text)}
                      disabled={locked}
                    />
                  </div>
                ) : (
                  <Input
                    size="large"
                    style={inputStyle}
                    ref={(el) => { blankInputRefs.current[i] = el?.input ?? el; }}
                    onFocus={() => { activeBlankRef.current = i; }}
                    prefix={<span style={{ color: '#999', fontSize: 13 }}>空位 {i + 1}</span>}
                    placeholder={`请输入第 ${i + 1} 个空位的答案`}
                    value={blankValues[i] || ''}
                    onChange={(e) => handleBlankChange(i, e.target.value)}
                    disabled={locked}
                  />
                )}
              </div>
            );
          })}
          {keyboardUsable && qtype === 'MultipleBlank' && (
            <Text type="secondary" style={{ fontSize: 16 }}>
              符号 / 字母难输入？点右下角「虚拟键盘」
            </Text>
          )}
          <Text type="secondary" style={{ fontSize: 16 }}>
            按题目空位顺序作答，全部空位填写后提交判分
          </Text>
        </div>
      )}

      {(qtype === 'FillBlank' || qtype === 'Text' || qtype === 'Textarea') && (
        <div>
          {qtype === 'FillBlank' ? (
            isStdCycle(stdParts[0]) ? (
              <CycleDecimalInput
                value={value?.type === 'text' ? value.text : ''}
                onChange={handleTextChange}
                disabled={locked}
              />
            ) : (
              hasWordSlots ? (
                <div>
                  <div className="practice-word-slots">
                    {Array.from({ length: wordSlotCount }).map((_, i) => (
                      <Input
                        key={i}
                        size="large"
                        variant="borderless"
                        className="practice-word-slot"
                        style={{
                          boxShadow: 'none',
                          outline: 'none',
                          background: 'transparent',
                          textAlign: 'center',
                          padding: '4px 2px 6px',
                        }}
                        ref={(el) => { blankInputRefs.current[i] = el?.input ?? el; }}
                        onFocus={() => { activeBlankRef.current = i; }}
                        placeholder=""
                        aria-label={`第 ${i + 1} 个单词`}
                        value={wordValues[i] || ''}
                        onChange={(e) => handleWordChange(i, e.target.value)}
                        disabled={locked}
                      />
                    ))}
                  </div>
                </div>
              ) : (
                <Input
                  size="large"
                  ref={(el) => { fillInputRef.current = el?.input ?? el; }}
                  placeholder="请输入答案"
                  value={value?.type === 'text' ? value.text : ''}
                  onChange={(e) => handleTextChange(e.target.value)}
                  disabled={locked}
                />
              )
            )
          ) : (
            <Input.TextArea
              rows={3}
              ref={(el) => { textAreaRef.current = el?.resizableTextArea?.textArea ?? el?.input ?? el; }}
              placeholder="请输入答案"
              value={value?.type === 'text' ? value.text : ''}
              onChange={(e) => handleTextChange(e.target.value)}
              disabled={locked}
            />
          )}
          {keyboardUsable && (
            <Text type="secondary" style={{ fontSize: 16 }}>
              符号 / 字母难输入？点右下角「虚拟键盘」
            </Text>
          )}
        </div>
      )}

      {/* ---- 确认提交按钮（专项/随机模式，作答后手动确认才判题） ---- */}
      {judgeMode && !result && (
        <Button
          type="primary"
          size="large"
          block
          disabled={!hasValue}
          onClick={onConfirm}
          style={{ marginTop: 22, height: 46, fontSize: 18 }}
        >
          确认提交
        </Button>
      )}

      {/* ---- 判题反馈区（确认后显示） ---- */}
      {judgeMode && result && (() => {
        // 多空填空部分命中（答对 ≥1 空但未全对）单独呈现为"部分正确"
        const hitCount = result.blankTotal
          ? (result.blankHits || []).filter((h) => h === 1).length : 0;
        const partial = result.correct === 0 && result.blankTotal > 0 && hitCount > 0;
        return (
          <div
            style={{
              marginTop: 26, padding: '18px 22px', borderRadius: 12,
              background: result.correct === 1 ? '#f6ffed' : partial ? '#fffbe6' : result.correct === 0 ? '#fff2f0' : '#fafafa',
              border: `1px solid ${result.correct === 1 ? '#b7eb8f' : partial ? '#ffe58f' : result.correct === 0 ? '#ffa39e' : '#e8e8e8'}`,
            }}
          >
            <Space style={{ marginBottom: result.correctAnswers.length ? 8 : 0 }}>
              {result.correct === 1 ? (
                <Text strong style={{ color: '#52c41a', fontSize: 18 }}>
                  <CheckCircleOutlined /> 回答正确
                </Text>
              ) : partial ? (
                <Text strong style={{ color: '#fa8c16', fontSize: 18 }}>
                  部分正确：答对 {hitCount}/{result.blankTotal} 空，本题得分 {result.earnedScore ?? 0} 分
                </Text>
              ) : result.correct === 0 ? (
                <Text strong style={{ color: '#ff4d4f', fontSize: 18 }}>
                  <CloseCircleOutlined /> 回答错误
                </Text>
              ) : (
                <Text strong style={{ color: '#faad14', fontSize: 18 }}>未判分（无标准答案）</Text>
              )}
            </Space>
            {(partial || result.correct === 0) && result.correctAnswers.length > 0 && (
              <div style={{ marginBottom: 8 }}>
                <Text type="secondary">正确答案：</Text>
                <Text strong style={{ color: '#52c41a' }}>
                  {formatCorrectAnswers(qtype, result.correctAnswers)}
                </Text>
              </div>
            )}
            {attr.examAnalysis && (
              <Paragraph style={{ margin: 0, color: '#666', fontSize: 18 }}>
                <Text strong>解析：</Text><RichContent text={attr.examAnalysis} />
              </Paragraph>
            )}
            {question?.knowledgePointPoints?.length > 0 && (
              <div style={{
                marginTop: 14, padding: '16px 18px', background: '#f2f9ff',
                borderLeft: '3px solid #64b5f6', borderRadius: 8,
              }}>
                <Text strong>本题知识点：{question.knowledgePointName}</Text>
                <ul style={{ margin: '6px 0 0', paddingLeft: 20, color: '#54647a' }}>
                  {question.knowledgePointPoints.map((p, i) => (
                    <li key={i}><RichContent text={p} /></li>
                  ))}
                </ul>
              </div>
            )}
          </div>
        );
      })()}

      {/* ---- 操作提示 ---- */}
      {judgeMode && !result && (
        <Text type="secondary" style={{ display: 'block', marginTop: 12, textAlign: 'center' }}>
          {qtype === 'Checkbox' ? '可多选，确认后提交判题' : '作答后点击「确认提交」判题'}
        </Text>
      )}
      {judgeMode && result && (
        <Text type="secondary" style={{ display: 'block', marginTop: 12, textAlign: 'center' }}>
          本题已判题，点击「下一题」继续
        </Text>
      )}
      {!judgeMode && (
        <Text type="secondary" style={{ display: 'block', marginTop: 12 }}>
          作答后点击「下一题」继续，全部完成后交卷统一判分
        </Text>
      )}

      {/* ---- 独立可收起虚拟键盘（右下角悬浮，仅在存在文本空位时渲染） ---- */}
      <VirtualKeyboard
        visible={keyboardUsable}
        defaultTab={keyboardDefaultTab}
        disabled={locked}
        onPick={handleKeyPick}
        onDelete={handleKeyDelete}
      />
    </div>
  );
}
