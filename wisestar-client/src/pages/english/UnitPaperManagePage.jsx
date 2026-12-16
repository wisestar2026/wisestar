/**
 * UnitPaperManagePage.jsx - 英语组卷与打印（后台管理端）
 *
 * 功能（URL: /english/unit-paper，权限复用 template:list）:
 *   1. 按 年级/册别/单元 从题库自动组卷（复用学员端检测组卷接口，剥离答案）
 *   2. 按学员错题生成针对性试卷：阅读理解和完形填空按整篇输出，不拆散文章
 *   3. 浏览器打印（window.print + 打印样式），可在系统打印对话框另存为 PDF
 *
 * 数据流:
 *   GET  /api/student/detect/units             按单元组卷的单元列表
 *   POST /api/student/detect/generate          按单元组卷（剥离标准答案与解析）
 *   GET  /api/english/paper/students           按学号/姓名搜索学员
 *   POST /api/english/paper/wrong              按学员英语错题生成针对性试卷
 */

import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Button, Card, Checkbox, Empty, Radio, Select, Space, Spin, Tag, Typography, message } from 'antd';
import { PrinterOutlined, ThunderboltOutlined } from '@ant-design/icons';
import { getDetectUnits, generateDetectPaper } from '../../api/detect';
import { generateEnglishWrongPaper, searchEnglishPaperStudents, getEnglishPaperStudentOptions } from '../../api/englishPaper';
import RichContent from '../../components/common/RichContent';
import { ENGLISH_GRADES } from '../../utils/englishOptions';
import './UnitPaperManagePage.css';

const { Text } = Typography;

/** 英语学科 ID */
const ENGLISH_SUBJECT_ID = '1003';

const GRADES = ENGLISH_GRADES;
const TERMS = ['上册', '下册'];
const COUNTS = [10, 15, 20, 36];

const TYPE_LABELS = {
  Radio: '单选题', Checkbox: '多选题', Select: '下拉题',
  FillBlank: '单项填空', Text: '多行文本', Score: '评分题',
  Remark: '备注说明', Judge: '判断题', MultipleBlank: '多项填空',
};

const OPTION_TYPES = ['Radio', 'Judge', 'Select', 'Checkbox'];

const dataOf = (res) => res?.data;

/** 需要作答横线的题型（非选项类） */
function needAnswerLines(qtype) {
  return !OPTION_TYPES.includes(qtype);
}

/** 选项字母 */
const letterOf = (index) => String.fromCharCode(65 + index);

/** 题目选项：阅读/完形由后端直接给 options，普通题从 schema.children 取 */
function optionsOf(q) {
  if (q.options?.length) return q.options;
  const children = q.schema?.children || [];
  return children
    .filter((child) => !child.type || child.type === 'Option')
    .map((child) => child.title || '');
}

/** 把含 {{n}} 的完形正文切成文本 / 空位片段 */
function tokenizeCloze(passage) {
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

function paragraphsOf(text) {
  return String(text || '')
    .replace(/\r\n?/g, '\n')
    .split(/\n+/)
    .map((line) => line.trim())
    .filter(Boolean);
}

/** 完形文章正文：保留整篇，空位显示为编号横线 */
function ClozePassage({ text }) {
  return (
    <div className="paper-passage-body">
      {paragraphsOf(text).map((paragraph, index) => (
        <p className="paper-passage-paragraph" key={index}>
          {tokenizeCloze(paragraph).map((part, partIndex) => (
            part.type === 'text'
              ? <span key={`t-${partIndex}`}>{part.text}</span>
              : (
                <span className="paper-cloze-blank" key={`b-${partIndex}`}>
                  ({part.no}) ______
                </span>
              )
          ))}
        </p>
      ))}
    </div>
  );
}

/** 单道小题（普通题、阅读小题、完形空位共用） */
function PaperQuestionBlock({ q, number }) {
  const schema = q.schema || {};
  const attr = schema.attribute || {};
  const stem = q.name || schema.title || '';
  const options = optionsOf(q);
  const showOptions = OPTION_TYPES.includes(q.questionType) && options.length > 0;

  return (
    <div className="paper-question">
      <div className="paper-q-head">
        <span className="paper-q-no">{number}.</span>
        {q.wrongCount > 0 && (
          <span className="paper-q-wrong" title={`该学员此前做错 ${q.wrongCount} 次`}>
            错题×{q.wrongCount}
          </span>
        )}
        {stem && <span className="paper-q-stem"><RichContent text={stem} /></span>}
        <Tag color="blue" bordered={false}>
          {q.questionTypeLabel || TYPE_LABELS[q.questionType] || q.questionType || '题目'}
        </Tag>
      </div>
      {attr.examImages?.length > 0 && (
        <div className="paper-q-images">
          {attr.examImages.map((img, i) => (
            <img key={i} src={img} alt="题目配图" />
          ))}
        </div>
      )}
      {showOptions && (
        <div className="paper-q-options">
          {options.map((opt, i) => (
            <div className="paper-option" key={`${opt}-${i}`}>
              <span className="paper-option-letter">{letterOf(i)}.</span>
              <span className="paper-option-text"><RichContent text={opt} /></span>
            </div>
          ))}
        </div>
      )}
      {!showOptions && needAnswerLines(q.questionType) && <div className="paper-answer-line" />}
    </div>
  );
}

/** 阅读 / 完形整篇块 */
function PassageBlock({ block, startIndex }) {
  const isCloze = block.type === 'cloze';
  return (
    <section className="paper-passage-block">
      <div className="paper-passage-head">
        <Tag color={isCloze ? 'purple' : 'cyan'} bordered={false}>
          {isCloze ? '完形填空' : '阅读理解'}
        </Tag>
        <span className="paper-passage-title">
          {block.title || (isCloze ? 'Cloze' : 'Reading')}
        </span>
        {block.unit && <span className="paper-passage-unit">{block.unit}</span>}
      </div>
      {isCloze ? <ClozePassage text={block.passage} /> : (
        <div className="paper-passage-body">
          {paragraphsOf(block.passage).map((paragraph, index) => (
            <p className="paper-passage-paragraph" key={index}>{paragraph}</p>
          ))}
        </div>
      )}
      <div className="paper-passage-questions">
        {(block.questions || []).map((q, index) => (
          <PaperQuestionBlock key={q.id || index} q={q} number={startIndex + index + 1} />
        ))}
      </div>
    </section>
  );
}

export default function UnitPaperManagePage() {
  const [mode, setMode] = useState('unit');
  const [grade, setGrade] = useState('');
  const [term, setTerm] = useState('');
  const [unitId, setUnitId] = useState('');
  const [questionCount, setQuestionCount] = useState(36);

  const [units, setUnits] = useState([]);
  const [loadingUnits, setLoadingUnits] = useState(false);

  const [students, setStudents] = useState([]);
  const [student, setStudent] = useState(null);
  const [searching, setSearching] = useState(false);
  const searchTimer = useRef(null);

  const [paperOptions, setPaperOptions] = useState({ modules: [], units: [] });
  const [loadingOptions, setLoadingOptions] = useState(false);
  const [paperModules, setPaperModules] = useState([]);
  const [paperUnits, setPaperUnits] = useState([]);
  const [prioritizeWeak, setPrioritizeWeak] = useState(true);

  const [generating, setGenerating] = useState(false);
  const [questions, setQuestions] = useState(null); // null=未组卷；[]=无题
  const [wrongPaper, setWrongPaper] = useState(null);
  const [withAnswers, setWithAnswers] = useState(true);

  const unitName = useMemo(
    () => units.find((u) => u.id === unitId)?.name || '',
    [units, unitId],
  );

  const unitConfigured = Boolean(grade && term && unitId);
  const configured = mode === 'unit' ? unitConfigured : Boolean(student);

  // 载入可选单元
  const loadUnits = useCallback(async () => {
    if (!grade || !term) {
      setUnits([]);
      return;
    }
    setLoadingUnits(true);
    try {
      const res = await getDetectUnits({ subjectId: ENGLISH_SUBJECT_ID, grade, term });
      const list = dataOf(res) || [];
      setUnits(list);
      setUnitId((prev) => (list.some((u) => u.id === prev) ? prev : ''));
    } catch {
      // 拦截器已统一提示
      setUnits([]);
    } finally {
      setLoadingUnits(false);
    }
  }, [grade, term]);

  useEffect(() => {
    loadUnits();
  }, [loadUnits]);

  useEffect(() => () => {
    if (searchTimer.current) clearTimeout(searchTimer.current);
  }, []);

  const loadStudents = useCallback(async (keyword) => {
    setSearching(true);
    try {
      const res = await searchEnglishPaperStudents(keyword);
      setStudents(dataOf(res) || []);
    } catch {
      setStudents([]);
    } finally {
      setSearching(false);
    }
  }, []);

  const handleStudentSearch = (value) => {
    if (searchTimer.current) clearTimeout(searchTimer.current);
    searchTimer.current = setTimeout(() => loadStudents(value), 300);
  };

  const loadStudentOptions = useCallback(async (studentId) => {
    if (!studentId) {
      setPaperOptions({ modules: [], units: [] });
      return;
    }
    setLoadingOptions(true);
    try {
      const res = await getEnglishPaperStudentOptions(studentId);
      setPaperOptions(dataOf(res) || { modules: [], units: [] });
    } catch {
      setPaperOptions({ modules: [], units: [] });
    } finally {
      setLoadingOptions(false);
    }
  }, []);

  const resetPaper = () => {
    setQuestions(null);
    setWrongPaper(null);
  };

  const switchMode = (nextMode) => {
    setMode(nextMode);
    resetPaper();
  };

  const handleGenerate = async () => {
    if (!configured) return;
    setGenerating(true);
    try {
      if (mode === 'student') {
        const res = await generateEnglishWrongPaper({
          studentId: student.id,
          questionCount,
          modules: paperModules,
          units: paperUnits,
          prioritizeWeak,
        });
        setWrongPaper(dataOf(res) || null);
        setQuestions(null);
      } else {
        const res = await generateDetectPaper({
          subjectId: ENGLISH_SUBJECT_ID,
          grade,
          term,
          chapterIds: [unitId],
          questionCount,
        });
        setQuestions(dataOf(res) || []);
        setWrongPaper(null);
      }
    } catch (e) {
      message.error(e?.message || '组卷失败，请稍后重试');
      resetPaper();
    } finally {
      setGenerating(false);
    }
  };

  const handlePrint = () => window.print();

  let runningNo = 0;
  const numberedBlocks = (wrongPaper?.blocks || []).map((block) => {
    const start = runningNo;
    runningNo += block.questions?.length || 0;
    return { block, start };
  });
  const wrongQuestions = (wrongPaper?.blocks || []).flatMap((block) => block.questions || []);

  return (
    <div className="paper-page">
      <div className="paper-toolbar no-print">
        <Space wrap>
          <Text strong>英语组卷</Text>
          <Radio.Group
            value={mode}
            onChange={(e) => switchMode(e.target.value)}
            optionType="button"
            options={[
              { value: 'unit', label: '按单元组卷' },
              { value: 'student', label: '按学员错题' },
            ]}
          />
          {mode === 'unit' ? (
            <>
              <Select
                placeholder="年级"
                style={{ width: 120 }}
                value={grade || undefined}
                onChange={(v) => { setGrade(v); resetPaper(); }}
                options={GRADES.map((g) => ({ value: g, label: g }))}
              />
              <Select
                placeholder="册别"
                style={{ width: 110 }}
                value={term || undefined}
                onChange={(v) => { setTerm(v); resetPaper(); }}
                options={TERMS.map((t) => ({ value: t, label: t }))}
              />
              <Select
                placeholder="单元"
                style={{ width: 200 }}
                loading={loadingUnits}
                disabled={!grade || !term}
                value={unitId || undefined}
                onChange={(v) => { setUnitId(v); resetPaper(); }}
                options={units.map((u) => ({ value: u.id, label: `${u.name}（${u.questionCount ?? 0} 题）` }))}
                notFoundContent={loadingUnits ? <Spin size="small" /> : '无可用单元'}
              />
            </>
          ) : (
            <>
            <Select
              showSearch
              allowClear
              style={{ width: 320 }}
              placeholder="输入学号或姓名搜索学员"
              value={student?.id}
              filterOption={false}
              loading={searching}
              onSearch={handleStudentSearch}
              onFocus={() => {
                if (!students.length) loadStudents('');
              }}
              onChange={(value) => {
                const picked = students.find((s) => s.id === value) || null;
                setStudent(picked);
                setPaperModules([]);
                setPaperUnits([]);
                loadStudentOptions(picked?.id);
                resetPaper();
              }}
              options={(student && !students.some((s) => s.id === student.id)
                ? [student, ...students]
                : students).map((s) => ({
                value: s.id,
                label: `${s.studentNo} ${s.name}${s.campus ? `（${s.campus}）` : ''}`,
              }))}
              notFoundContent={searching ? <Spin size="small" /> : '无匹配学员'}
            />
            <Select
              mode="multiple"
              allowClear
              style={{ minWidth: 180 }}
              placeholder="题型（默认全部）"
              disabled={!student}
              loading={loadingOptions}
              value={paperModules}
              onChange={setPaperModules}
              options={(paperOptions.modules || []).map((m) => ({
                value: m.value,
                label: `${m.label}（${m.count}）`,
              }))}
              notFoundContent={loadingOptions ? <Spin size="small" /> : '暂无题型'}
            />
            <Select
              mode="multiple"
              allowClear
              style={{ minWidth: 220 }}
              placeholder="单元（默认全部，薄弱在前）"
              disabled={!student}
              loading={loadingOptions}
              value={paperUnits}
              onChange={setPaperUnits}
              options={(paperOptions.units || []).map((u) => ({
                value: u.value,
                label: `${u.value}（${u.count} 错）`,
              }))}
              notFoundContent={loadingOptions ? <Spin size="small" /> : '暂无单元'}
            />
            <Checkbox checked={prioritizeWeak} onChange={(e) => setPrioritizeWeak(e.target.checked)}>
              薄弱优先
            </Checkbox>
            </>
          )}
          <Select
            style={{ width: 120 }}
            value={questionCount}
            onChange={setQuestionCount}
            options={COUNTS.map((c) => ({ value: c, label: `${c} 题` }))}
          />
          <Button
            type="primary"
            icon={<ThunderboltOutlined />}
            loading={generating}
            disabled={!configured}
            onClick={handleGenerate}
          >
            {mode === 'student' ? '生成错题卷' : '生成练习卷'}
          </Button>
        </Space>

        {(questions?.length > 0 || wrongPaper) && (
          <Space>
            {wrongPaper && (
              <Checkbox checked={withAnswers} onChange={(e) => setWithAnswers(e.target.checked)}>
                打印含答案解析
              </Checkbox>
            )}
            <Button icon={<PrinterOutlined />} onClick={handlePrint}>打印 / 导出 PDF</Button>
            <Button onClick={resetPaper}>返回配置</Button>
          </Space>
        )}
      </div>

      {mode === 'student' && !wrongPaper && (
        <Card className="no-print">
          <Empty
            description={student
              ? `按该学员最近 ${questionCount} 道英语错题组卷，可筛选题型/单元并优先薄弱错题；阅读/完形按整篇输出`
              : '请先搜索并选择学员'}
            image={Empty.PRESENTED_IMAGE_SIMPLE}
          />
        </Card>
      )}

      {mode === 'unit' && !questions && (
        <Card className="no-print">
          <Empty
            description={unitConfigured ? '点击「生成练习卷」按单元组卷' : '请选择年级、册别与单元'}
            image={Empty.PRESENTED_IMAGE_SIMPLE}
          />
        </Card>
      )}

      {mode === 'unit' && questions && questions.length === 0 && (
        <Card className="no-print">
          <Empty description="该单元暂无可用题目，请先在「英语题目」中补充题库" image={Empty.PRESENTED_IMAGE_SIMPLE} />
        </Card>
      )}

      {mode === 'unit' && questions && questions.length > 0 && (
        <div className="paper">
          <h1 className="paper-title">{grade}{term} 英语 · {unitName} 单元练习卷</h1>
          <div className="paper-meta">
            <span>姓名：________________</span>
            <span>班级：________________</span>
            <span>得分：________</span>
            <span>日期：________________</span>
          </div>
          <div className="paper-tip">本卷共 {questions.length} 题，请认真作答。</div>

          {questions.map((q, idx) => (
            <PaperQuestionBlock key={q.id || idx} q={q} number={idx + 1} />
          ))}
        </div>
      )}

      {mode === 'student' && wrongPaper && (
        <>
          {(wrongPaper.warnings || []).length > 0 && (
            <Card className="no-print paper-warnings" size="small">
              {(wrongPaper.warnings || []).map((text, index) => (
                <div key={index} className="paper-warning-item">{text}</div>
              ))}
            </Card>
          )}

          {wrongPaper.questionCount === 0 ? (
            <Card className="no-print">
              <Empty description="该学员暂无可还原的英语错题" image={Empty.PRESENTED_IMAGE_SIMPLE} />
            </Card>
          ) : (
            <div className="paper">
              <h1 className="paper-title">{wrongPaper.title || '英语错题针对性练习卷'}</h1>
              <div className="paper-meta">
                <span>姓名：{wrongPaper.studentName || '________________'}</span>
                <span>学号：{wrongPaper.studentNo || '________________'}</span>
                <span>班级：________________</span>
                <span>得分：________</span>
                <span>日期：________________</span>
              </div>
              <div className="paper-tip">
                本卷共 {wrongPaper.questionCount} 题，来自该学员 {wrongPaper.wrongQuestionCount || 0} 道英语错题；
                阅读理解和完形填空按整篇呈现。生成于 {wrongPaper.generatedAt}。
              </div>

              {numberedBlocks.map(({ block, start }) => (
                block.type === 'reading' || block.type === 'cloze'
                  ? <PassageBlock key={`${block.type}-${block.unit}-${block.title}`} block={block} startIndex={start} />
                  : (
                    <div key={block.questions?.[0]?.id || block.title}>
                      {block.questions?.map((q, index) => (
                        <PaperQuestionBlock key={q.id || index} q={q} number={start + index + 1} />
                      ))}
                    </div>
                  )
              ))}

              {withAnswers && (
                <div className="paper-answers">
                  <h2 className="paper-answers-title">参考答案与解析</h2>
                  {wrongQuestions.map((q, index) => (
                    <div className="paper-answer-item" key={`a-${q.id || index}`}>
                      <span className="paper-answer-no">{index + 1}.</span>
                      <span className="paper-answer-value">{q.answerText || '（无标准答案）'}</span>
                      {q.analysis ? (
                        <div className="paper-answer-analysis">
                          <RichContent text={q.analysis} />
                        </div>
                      ) : null}
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}
        </>
      )}
    </div>
  );
}
