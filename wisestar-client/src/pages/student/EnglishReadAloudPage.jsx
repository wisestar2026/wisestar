/**
 * EnglishReadAloudPage.jsx - 学员端英语「课本跟读」
 *
 * 功能:
 *   1. 按当前版本/年级/册别/单元加载课本跟读篇章（篇章 + 逐句中英文）
 *   2. 逐句播放原音（服务端语音包合成，不使用浏览器语音合成）
 *   3. 麦克风录音跟读，录完可回放对比
 *   4. 录音自动打分（发音/流畅/完整/语速/音量五项 + 个人音色校准 + 逐词听感提示，60 分以上记为已跟读）
 *   5. 本地标记已跟读句子，纯前端练习，不上传录音
 *
 * URL: /student/english/read-aloud?unit=xxx
 * 被谁引用: App.jsx 路由表；入口来自英语学习中心模块卡
 */

import { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Modal, Spin, message } from 'antd';
import useStudentStore from '../../stores/useStudentStore';
import { getEnglishReadAloud } from '../../api/englishStudent';
import { getEnglishAudioUrl, speakEnglish } from '../../utils/english';
import {
  getSpeakerBaseline, rememberSpeakerDistance, scoreLevel, scorePronunciation,
} from '../../utils/pronunciationScore';
import useUserStore from '../../stores/useUserStore';
import './EnglishReadAloudPage.css';

export default function EnglishReadAloudPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const unit = searchParams.get('unit') || '';
  const version = useStudentStore((s) => s.version);
  const grade = useStudentStore((s) => s.grade);
  const term = useStudentStore((s) => s.term);
  const user = useUserStore((s) => s.user);
  const speakerKey = user?.username || user?.name || (user?.id != null ? String(user.id) : 'local');

  const [passages, setPassages] = useState([]);
  const [scores, setScores] = useState({});
  const [loading, setLoading] = useState(true);
  const [recordingId, setRecordingId] = useState(null);
  const [recordings, setRecordings] = useState({});
  const [practiced, setPracticed] = useState({});
  const recorderRef = useRef(null);
  const chunksRef = useRef([]);
  const streamRef = useRef(null);

  const load = useCallback(() => {
    if (!unit) {
      setLoading(false);
      return;
    }
    setLoading(true);
    setPracticed({});
    setRecordings({});
    setScores({});
    getEnglishReadAloud({ version, grade, term, unit })
      .then((res) => setPassages(res?.data || []))
      .catch(() => message.error('课本跟读内容加载失败'))
      .finally(() => setLoading(false));
  }, [version, grade, term, unit]);

  useEffect(() => {
    load();
  }, [load]);

  // 离开页面时释放麦克风与录音 URL
  useEffect(() => () => {
    if (recorderRef.current?.state === 'recording') {
      recorderRef.current.stop();
    }
    streamRef.current?.getTracks?.().forEach((track) => track.stop());
  }, []);

  const startRecord = async (key, text) => {
    if (!navigator.mediaDevices?.getUserMedia || typeof window.MediaRecorder === 'undefined') {
      message.warning('当前浏览器不支持录音，请使用 Chrome / Edge 最新版');
      return;
    }
    try {
      if (recorderRef.current?.state === 'recording') {
        recorderRef.current.stop();
      }
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      streamRef.current = stream;
      chunksRef.current = [];
      const recorder = new MediaRecorder(stream);
      recorder.ondataavailable = (event) => {
        if (event.data.size > 0) chunksRef.current.push(event.data);
      };
      recorder.onstop = () => {
        const blob = new Blob(chunksRef.current, { type: recorder.mimeType || 'audio/webm' });
        setRecordings((prev) => {
          if (prev[key]) URL.revokeObjectURL(prev[key]);
          return { ...prev, [key]: URL.createObjectURL(blob) };
        });
        stream.getTracks().forEach((track) => track.stop());
        setRecordingId(null);
        markAndScore(key, text, blob);
      };
      recorder.start();
      recorderRef.current = recorder;
      setRecordingId(key);
    } catch {
      message.error('无法使用麦克风，请检查浏览器录音权限');
    }
  };

  const stopRecord = () => {
    if (recorderRef.current?.state === 'recording') {
      recorderRef.current.stop();
    }
  };

  // 录音打分：与原音做 MFCC + DTW 比对，并结合该学员的历史音色基线；
  // 逐词提示来自对齐路径，属于「和原音差异最大」的听感参考，不做语音识别
  const markAndScore = (key, text, blob) => {
    setScores((prev) => ({ ...prev, [key]: { status: 'scoring' } }));
    getEnglishAudioUrl(text).then(async (referenceUrl) => {
      if (!referenceUrl) {
        setScores((prev) => ({ ...prev, [key]: { status: 'fail', tips: ['暂时拿不到原音，本次不打分'] } }));
        setPracticed((prev) => ({ ...prev, [key]: true }));
        return;
      }
      const result = await scorePronunciation(blob, referenceUrl, {
        text,
        baselineDistance: getSpeakerBaseline(speakerKey),
      });
      if (!result.ok) {
        const reason = result.reason === 'no-speech' || result.reason === 'too-short'
          ? '没有听清，请靠近麦克风完整读完一句'
          : '本次录音无法识别，请再读一次';
        setScores((prev) => ({ ...prev, [key]: { status: 'fail', tips: [reason] } }));
        setPracticed((prev) => ({ ...prev, [key]: true }));
        return;
      }
      // 只把「读完且音量够」的录音计入个人音色基线，避免半句/静音拉偏基准
      if (result.distance != null && result.completeness >= 55 && result.volume >= 25) {
        rememberSpeakerDistance(speakerKey, result.distance);
      }
      setScores((prev) => ({ ...prev, [key]: { status: 'done', ...result } }));
      setPracticed((prev) => ({ ...prev, [key]: result.score >= 60 }));
    }).catch(() => {
      setScores((prev) => ({ ...prev, [key]: { status: 'fail', tips: ['打分失败，请再读一次'] } }));
      setPracticed((prev) => ({ ...prev, [key]: true }));
    });
  };

  // 播放原音：统一走服务端语音包，拿不到音频时明确提示，避免出现「点了没反应」的哑按钮
  const playLine = (text) => {
    speakEnglish(text).then((ok) => {
      if (!ok) {
        message.warning('暂时拿不到原音，请检查网络后重试');
      }
    });
  };

  // 语音自检：只检查服务端语音包是否可用（项目不再使用浏览器自带语音合成）
  const runSpeechCheck = async () => {
    const url = await getEnglishAudioUrl('Hello, this is a voice test.');
    const rows = [
      `服务端语音包：${url ? '可用' : '不可用（请检查后端 TTS 配置与网络）'}`,
      `试听：${url ? await speakEnglish('Hello, this is a voice test.') ? '成功' : '失败' : '跳过'}`,
      '说明：英语朗读统一由服务端语音包合成，不使用浏览器自带语音。',
    ];
    Modal.info({
      title: '语音自检',
      width: 560,
      content: (
        <div className="eng-ra-check">
          {rows.map((row) => <div key={row}>{row}</div>)}
        </div>
      ),
    });
  };

  if (loading) {
    return <div className="eng-ra-wrap"><div className="eng-ra-loading"><Spin size="large" /></div></div>;
  }

  if (!unit || passages.length === 0) {
    return (
      <div className="eng-ra-wrap">
        <div className="eng-ra-empty">
          <div className="eng-ra-empty-emoji">🎤</div>
          <div className="eng-ra-empty-title">{!unit ? '未选择单元' : '本单元暂无跟读内容'}</div>
          <button type="button" className="eng-ra-btn" onClick={() => navigate('/student/english')}>返回英语学习中心</button>
        </div>
      </div>
    );
  }

  const totalLines = passages.reduce((sum, passage) => sum + (passage.lines?.length || 0), 0);
  const doneCount = Object.keys(practiced).length;

  return (
    <div className="eng-ra-wrap">
      <div className="eng-ra-head">
        <button type="button" className="eng-ra-back" onClick={() => navigate('/student/english')}>← 返回学习中心</button>
        <div>
          <div className="eng-ra-unit">{unit} · 课本跟读</div>
          <div className="eng-ra-title">听一句，读一句</div>
        </div>
        <div className="eng-ra-progress">
          <b>{doneCount}</b><span>/{totalLines} 句已跟读</span>
        </div>
      </div>

      <div className="eng-ra-list">
        {passages.map((passage, pi) => (
          <section className="eng-ra-passage" key={passage.id || `${passage.title}-${pi}`}>
            <div className="eng-ra-passage-head">
              <div className="eng-ra-passage-title">{passage.title || `课文 ${pi + 1}`}</div>
              <div className="eng-ra-passage-meta">{(passage.lines || []).length} 句</div>
            </div>
            <div className="eng-ra-lines">
              {(passage.lines || []).map((line, li) => {
                const key = `${pi}-${li}`;
                const isRecording = recordingId === key;
                return (
                  <div className={`eng-ra-card ${practiced[key] ? 'done' : ''}`} key={key}>
                    <div className="eng-ra-index">{li + 1}</div>
                    <div className="eng-ra-body">
                      <div className="eng-ra-en">{line.en}</div>
                      {line.zh && <div className="eng-ra-zh">{line.zh}</div>}
                      {recordings[key] && (
                        <audio className="eng-ra-audio" controls src={recordings[key]}>
                          <track kind="captions" />
                        </audio>
                      )}
                      {scores[key]?.status === 'scoring' && (
                        <div className="eng-ra-score is-scoring">正在打分…</div>
                      )}
                      {scores[key]?.status === 'fail' && (
                        <div className="eng-ra-score is-retry">
                          {scores[key].tips.map((tip) => <span key={tip}>{tip}</span>)}
                        </div>
                      )}
                      {scores[key]?.status === 'done' && (
                        <div className={`eng-ra-score is-${scoreLevel(scores[key].score).key}`}>
                          <div className="eng-ra-score-top">
                            <span className="eng-ra-score-main">
                              <b>{scores[key].score}</b> 分
                              <em>{scoreLevel(scores[key].score).label}</em>
                            </span>
                            <span className="eng-ra-score-pace">
                              {scores[key].wpm} 词/分 · 用时 {scores[key].spokenSeconds}s（原音 {scores[key].referenceSeconds}s）
                              {scores[key].pauseCount > 0 ? ` · 停顿 ${scores[key].pauseCount} 次` : ''}
                            </span>
                          </div>
                          {scores[key].summary && (
                            <div className="eng-ra-summary">{scores[key].summary}</div>
                          )}
                          <div className="eng-ra-dims">
                            {[
                              ['发音', scores[key].timbre],
                              ['流畅', scores[key].fluency],
                              ['完整', scores[key].completeness],
                              ['语速', scores[key].pace],
                              ['音量', scores[key].volume],
                            ].map(([name, value]) => (
                              <span className="eng-ra-dim" key={name}>
                                <label>{name}</label>
                                <i><u style={{ width: `${Math.max(4, value)}%` }} /></i>
                                <b>{value}</b>
                              </span>
                            ))}
                          </div>
                          {scores[key].words?.length > 0 && (
                            <div className="eng-ra-words">
                              <span className="eng-ra-words-title">逐词听感（绿=贴近 · 黄=再清楚 · 红=重点 · 灰=漏读）</span>
                              {scores[key].words.map((word) => (
                                <span
                                  className={`eng-ra-word is-${word.level}`}
                                  key={`${word.index}-${word.word}`}
                                  title={word.reason}
                                >
                                  {word.word}
                                </span>
                              ))}
                            </div>
                          )}
                          {scores[key].weakWords?.length > 0 && (
                            <div className="eng-ra-weak">
                              <span className="eng-ra-weak-title">建议重点跟读</span>
                              {scores[key].weakWords.map((word) => (
                                <span className="eng-ra-weak-item" key={`weak-${word.index}`}>
                                  <b>{word.word}</b>{word.reason}
                                </span>
                              ))}
                            </div>
                          )}
                          {scores[key].personalized && (
                            <div className="eng-ra-personal">
                              已按你平时的音色和语速校准，带一点口音不会硬扣分。
                            </div>
                          )}
                          {scores[key].tips.map((tip) => <span key={tip}>{tip}</span>)}
                        </div>
                      )}
                    </div>
                    <div className="eng-ra-actions">
                      <button
                        type="button"
                        className="eng-ra-play"
                        onClick={() => playLine(line.en)}
                      >
                        🔊 听原音
                      </button>
                      {isRecording ? (
                        <button type="button" className="eng-ra-record is-recording" onClick={stopRecord}>
                          ⏹ 停止录音
                        </button>
                      ) : (
                        <button
                          type="button"
                          className="eng-ra-record"
                          disabled={Boolean(recordingId)}
                          onClick={() => startRecord(key, line.en)}
                        >
                          🎤 跟读
                        </button>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          </section>
        ))}
      </div>

      <div className="eng-ra-tip">
        小提示：先听原音，再跟着完整读一遍，录完自动打分（60 分以上记为已跟读）。系统会从发音、流畅、完整、语速、音量五个方面评价，并标出和原音差异较大的词；词级提示只是听感参考，带点口音没关系，不联网、录音不上传。
        <button type="button" className="eng-ra-check-btn" onClick={runSpeechCheck}>
          语音自检
        </button>
      </div>
    </div>
  );
}
