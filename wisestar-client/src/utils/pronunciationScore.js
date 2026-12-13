/**
 * pronunciationScore.js - 英语跟读打分（离线，纯前端）
 *
 * 目标是「判通顺、判有没有明显卡顿或漏读」，口音与音色差异尽量不扣分。五项：
 *   1. 发音接近度 25%：MFCC + DTW 与原音的频谱走势比对，零分点放宽到 8；首次朗读用
 *      绝对距离，之后结合作者本人的历史音色基线做校准，带口音/换设备不会一直低分
 *   2. 流畅度 25%：只把 ≥400ms 的空档算卡顿，且停顿占比要到 32% 才开始扣分——孩子
 *      读得慢一点、词间稍作停顿都不影响，只有明显的「一句一顿」才会掉下来
 *   3. 完整度 20%：有效朗读时长与原音之比（±25% 以内算读完，容得下读快读慢；
 *      只读半句会因为时长明显偏短被压分）
 *   4. 语速 20%：整句朗读跨度与原音的比值，落在 0.85~1.4 倍之间满分，过快/过慢
 *      再提示跟紧或读完整
 *   5. 音量 10%：声压级太小扣分并提示靠近麦克风
 *
 * 逐词反馈（同一句录音）：把 DTW 对齐路径按原音词边界切段，统计每个词的对齐代价与
 * 覆盖率，给出「贴近原音 / 发音不够清晰 / 发音偏差较大 / 可能漏读」的听感提示。
 * 词边界按音节数估计，并用原音的能量低谷做校正；这是对齐提示，不是语音识别。
 *
 * 说明: 这是离线练读反馈，不是音素级评测，也不做语音识别（不联网、不上传录音）。
 * 因此它无法判定「读的具体是哪个错词」，只提示「哪个词和原音差异最大」。
 *
 * 依赖: Web Audio API（decodeAudioData / OfflineAudioContext）。
 */

const TARGET_RATE = 8000;
const FRAME_SIZE = 256; // 32ms
const HOP_SIZE = 128; // 16ms
const FFT_SIZE = 256;
const MEL_BANDS = 26;
const MFCC_COUNT = 12;
const MIN_VOICED_SECONDS = 0.3;

/** 频谱距离的“零分点”：距离 ≥ 该值视为完全不像（换音色/带口音通常在 3~4 之间，只掉几个点） */
const DISTANCE_ZERO = 8;
const WEIGHT_PRONUNCIATION = 0.25;
const WEIGHT_FLUENCY = 0.25;
const WEIGHT_COMPLETE = 0.2;
const WEIGHT_PACE = 0.2;
const WEIGHT_VOLUME = 0.1;
/** 只有超过该时长的空档才算“卡顿”，孩子词间喘口气不扣分 */
const PAUSE_SECONDS = 0.4;
/** 逐词听感里，内部静音达到该时长才视为一次词间停顿 */
const SHORT_PAUSE_SECONDS = 0.25;
const HOP_SECONDS = HOP_SIZE / TARGET_RATE;
/** 个人音色基线：只存最近若干次的有效距离，不存录音 */
const BASELINE_KEY = 'wisestar.readaloud.baseline.v1';
const BASELINE_MAX = 12;

let audioContext = null;

function getAudioContext() {
  if (!audioContext) {
    const Ctx = window.AudioContext || window.webkitAudioContext;
    audioContext = new Ctx();
  }
  return audioContext;
}

/** 把 Blob / ArrayBuffer / URL 统一读成 ArrayBuffer */
async function toArrayBuffer(source) {
  if (source instanceof ArrayBuffer) return source;
  if (source instanceof Blob) return source.arrayBuffer();
  if (typeof source === 'string') {
    const response = await fetch(source);
    if (!response.ok) throw new Error(`音频读取失败：${response.status}`);
    return response.arrayBuffer();
  }
  throw new Error('不支持的音频来源');
}

/** 解码音频并重采样到 8kHz 单声道 Float32 */
async function loadSamples(source) {
  const buffer = await toArrayBuffer(source);
  const decoded = await getAudioContext().decodeAudioData(buffer.slice(0));
  const frames = Math.max(1, Math.ceil(decoded.duration * TARGET_RATE));
  const offline = new OfflineAudioContext(1, frames, TARGET_RATE);
  const node = offline.createBufferSource();
  node.buffer = decoded;
  node.connect(offline.destination);
  node.start();
  const rendered = await offline.startRendering();
  return rendered.getChannelData(0);
}

/** 每帧能量（与 MFCC 帧对齐） */
function frameEnergy(samples) {
  const frameCount = Math.max(1, Math.floor((samples.length - FRAME_SIZE) / HOP_SIZE) + 1);
  const energy = new Float32Array(frameCount);
  for (let f = 0; f < frameCount; f += 1) {
    let sum = 0;
    const start = f * HOP_SIZE;
    const end = Math.min(start + FRAME_SIZE, samples.length);
    for (let i = start; i < end; i += 1) sum += samples[i] * samples[i];
    energy[f] = Math.sqrt(sum / FRAME_SIZE);
  }
  return energy;
}

function peakOf(values) {
  let peak = 0;
  for (let i = 0; i < values.length; i += 1) if (values[i] > peak) peak = values[i];
  return peak;
}

/** 按能量裁剪首尾静音，返回说话段的采样区间 */
function voiceBounds(energy, totalLength) {
  const threshold = Math.max(0.004, peakOf(energy) * 0.06);
  let first = -1;
  let last = -1;
  for (let i = 0; i < energy.length; i += 1) {
    if (energy[i] >= threshold) {
      if (first < 0) first = i;
      last = i;
    }
  }
  if (first < 0) return null;
  return [first * HOP_SIZE, Math.min(totalLength, (last + 1) * HOP_SIZE)];
}

/** 梅尔滤波器组（80~3800Hz，26 组三角窗） */
function buildMelFilterbank() {
  const hzToMel = (hz) => 2595 * Math.log10(1 + hz / 700);
  const melToHz = (mel) => 700 * (10 ** (mel / 2595) - 1);
  const minMel = hzToMel(80);
  const maxMel = hzToMel(3800);
  const bins = [];
  for (let i = 0; i < MEL_BANDS + 2; i += 1) {
    const mel = minMel + ((maxMel - minMel) * i) / (MEL_BANDS + 1);
    bins.push(Math.floor(((FFT_SIZE + 1) * melToHz(mel)) / TARGET_RATE));
  }
  const filters = [];
  for (let i = 0; i < MEL_BANDS; i += 1) {
    const left = bins[i];
    const center = Math.max(bins[i + 1], left + 1);
    const right = Math.max(bins[i + 2], center + 1);
    const weights = new Float32Array(FFT_SIZE / 2 + 1);
    for (let k = left; k < center && k < weights.length; k += 1) {
      weights[k] = (k - left) / (center - left);
    }
    for (let k = center; k < right && k < weights.length; k += 1) {
      weights[k] = (right - k) / (right - center);
    }
    filters.push(weights);
  }
  return filters;
}

/** 预先算好三角窗与 DCT 矩阵，避免每帧重复计算 */
const HAMMING = (() => {
  const win = new Float32Array(FRAME_SIZE);
  for (let i = 0; i < FRAME_SIZE; i += 1) {
    win[i] = 0.54 - 0.46 * Math.cos((2 * Math.PI * i) / (FRAME_SIZE - 1));
  }
  return win;
})();

const MEL_FILTERS = buildMelFilterbank();

const DCT_MATRIX = (() => {
  const matrix = [];
  for (let c = 1; c <= MFCC_COUNT; c += 1) {
    const row = new Float32Array(MEL_BANDS);
    for (let m = 0; m < MEL_BANDS; m += 1) {
      row[m] = Math.cos((Math.PI * c * (m + 0.5)) / MEL_BANDS);
    }
    matrix.push(row);
  }
  return matrix;
})();

/** 原地基 2 FFT（长度 256） */
function fft(re, im) {
  const n = re.length;
  for (let i = 1, j = 0; i < n; i += 1) {
    let bit = n >> 1;
    for (; j & bit; bit >>= 1) j ^= bit;
    j ^= bit;
    if (i < j) {
      [re[i], re[j]] = [re[j], re[i]];
      [im[i], im[j]] = [im[j], im[i]];
    }
  }
  for (let len = 2; len <= n; len <<= 1) {
    const angle = (-2 * Math.PI) / len;
    const half = len >> 1;
    for (let i = 0; i < n; i += len) {
      for (let k = 0; k < half; k += 1) {
        const cos = Math.cos(angle * k);
        const sin = Math.sin(angle * k);
        const xr = re[i + k + half] * cos - im[i + k + half] * sin;
        const xi = re[i + k + half] * sin + im[i + k + half] * cos;
        re[i + k + half] = re[i + k] - xr;
        im[i + k + half] = im[i + k] - xi;
        re[i + k] += xr;
        im[i + k] += xi;
      }
    }
  }
}

/** 计算 MFCC 序列：每帧 12 维倒谱系数 */
function mfccFrames(samples) {
  const frameCount = Math.max(1, Math.floor((samples.length - FRAME_SIZE) / HOP_SIZE) + 1);
  const frames = [];
  const re = new Float32Array(FFT_SIZE);
  const im = new Float32Array(FFT_SIZE);
  const power = new Float32Array(FFT_SIZE / 2 + 1);

  for (let f = 0; f < frameCount; f += 1) {
    const start = f * HOP_SIZE;
    re.fill(0);
    im.fill(0);
    for (let i = 0; i < FRAME_SIZE; i += 1) {
      const index = start + i;
      const value = index < samples.length ? samples[index] : 0;
      re[i] = value * HAMMING[i];
    }
    fft(re, im);
    for (let k = 0; k < power.length; k += 1) {
      power[k] = re[k] * re[k] + im[k] * im[k];
    }
    const mel = new Float32Array(MEL_BANDS);
    for (let m = 0; m < MEL_BANDS; m += 1) {
      const weights = MEL_FILTERS[m];
      let sum = 0;
      for (let k = 0; k < weights.length; k += 1) sum += weights[k] * power[k];
      mel[m] = Math.log(sum + 1e-8);
    }
    const ceps = new Float32Array(MFCC_COUNT);
    for (let c = 0; c < MFCC_COUNT; c += 1) {
      const row = DCT_MATRIX[c];
      let sum = 0;
      for (let m = 0; m < MEL_BANDS; m += 1) sum += row[m] * mel[m];
      ceps[c] = sum;
    }
    frames.push(ceps);
  }
  return frames;
}

/** 倒谱均值方差归一化 + 低阶系数降权 + 帧平滑：压掉音色/麦克风差异，只留内容轮廓 */
function normalizeFrames(frames) {
  if (!frames.length) return frames;
  const mean = new Float32Array(MFCC_COUNT);
  frames.forEach((frame) => {
    for (let c = 0; c < MFCC_COUNT; c += 1) mean[c] += frame[c] / frames.length;
  });
  const std = new Float32Array(MFCC_COUNT);
  frames.forEach((frame) => {
    for (let c = 0; c < MFCC_COUNT; c += 1) std[c] += ((frame[c] - mean[c]) ** 2) / frames.length;
  });
  for (let c = 0; c < MFCC_COUNT; c += 1) {
    std[c] = Math.max(Math.sqrt(std[c]), 1e-3);
  }
  const normalized = frames.map((frame) => {
    const next = new Float32Array(MFCC_COUNT);
    for (let c = 0; c < MFCC_COUNT; c += 1) {
      // 前两阶主要反映增益与声道，降权后换人读同一句的距离显著变小
      const weight = c < 2 ? 0.7 : 1;
      next[c] = ((frame[c] - mean[c]) / std[c]) * weight;
    }
    return next;
  });
  // 帧平滑 ±2 帧（约 ±32ms）：抑制噪声与混响造成的抖动
  const smooth = 2;
  return normalized.map((_, i) => {
    const acc = new Float32Array(MFCC_COUNT);
    let count = 0;
    for (let offset = -smooth; offset <= smooth; offset += 1) {
      const j = i + offset;
      if (j < 0 || j >= normalized.length) continue;
      for (let c = 0; c < MFCC_COUNT; c += 1) acc[c] += normalized[j][c];
      count += 1;
    }
    for (let c = 0; c < MFCC_COUNT; c += 1) acc[c] /= count;
    return acc;
  });
}

/**
 * DTW 强制对齐（Sakoe-Chiba 带约束）。
 * 返回 { distance, path }：distance 为平均帧距离，path 为按参考帧递增的
 * [{ r: 参考帧, s: 学员帧, c: 该步距离 }]，供逐词分析使用。
 */
function dtwAlign(a, b) {
  const n = a.length;
  const m = b.length;
  if (!n || !m) return null;
  const band = Math.max(Math.abs(n - m) + Math.round(0.3 * Math.max(n, m)), 8);
  const width = m + 1;
  // 只保留两行代价，方向矩阵按帧存 Uint8，长句也不会占用过多内存
  const dir = new Uint8Array((n + 1) * width);
  let prev = new Float64Array(width).fill(Number.POSITIVE_INFINITY);
  let cur = new Float64Array(width);
  prev[0] = 0;
  for (let i = 1; i <= n; i += 1) {
    cur.fill(Number.POSITIVE_INFINITY);
    const lo = Math.max(1, i - band);
    const hi = Math.min(m, i + band);
    const fa = a[i - 1];
    for (let j = lo; j <= hi; j += 1) {
      const fb = b[j - 1];
      let sum = 0;
      for (let c = 0; c < MFCC_COUNT; c += 1) {
        const diff = fa[c] - fb[c];
        sum += diff * diff;
      }
      const cost = Math.sqrt(sum);
      const diag = prev[j - 1];
      const up = prev[j];
      const left = cur[j - 1];
      let best = diag;
      let flag = 1; // 1=对角线 2=参考帧前进 3=学员帧前进
      if (up < best) { best = up; flag = 2; }
      if (left < best) { best = left; flag = 3; }
      if (!Number.isFinite(best)) continue;
      cur[j] = cost + best;
      dir[i * width + j] = flag;
    }
    const swap = prev;
    prev = cur;
    cur = swap;
  }
  const total = prev[m];
  if (!Number.isFinite(total)) return null;
  const path = [];
  let i = n;
  let j = m;
  while (i > 0 && j > 0) {
    const flag = dir[i * width + j];
    if (!flag) break;
    const fa = a[i - 1];
    const fb = b[j - 1];
    let sum = 0;
    for (let c = 0; c < MFCC_COUNT; c += 1) {
      const diff = fa[c] - fb[c];
      sum += diff * diff;
    }
    path.push({ r: i - 1, s: j - 1, c: Math.sqrt(sum) });
    if (flag === 1) { i -= 1; j -= 1; } else if (flag === 2) { i -= 1; } else { j -= 1; }
  }
  path.reverse();
  return { distance: total / Math.max(n, m), path };
}

function rms(samples) {
  let sum = 0;
  for (let i = 0; i < samples.length; i += 1) sum += samples[i] * samples[i];
  return Math.sqrt(sum / Math.max(1, samples.length));
}

function clamp01(value) {
  return Math.min(1, Math.max(0, value));
}

/** 统计朗读段内的有效帧、停顿与整句跨度 */
function speechStats(samples) {
  const energy = frameEnergy(samples);
  const threshold = Math.max(0.004, peakOf(energy) * 0.1);
  let voicedFrames = 0;
  let pauseFrames = 0;
  let pauseCount = 0;
  let longestPauseFrames = 0;
  let run = 0;
  let first = -1;
  let last = -1;
  for (let i = 0; i < energy.length; i += 1) {
    if (energy[i] >= threshold) {
      if (first >= 0 && run > 0) {
        // 只统计说话段内部的停顿，开头/结尾的静音不算
        if (run * HOP_SECONDS >= SHORT_PAUSE_SECONDS) pauseCount += 1;
        if (run > longestPauseFrames) longestPauseFrames = run;
        if (run * HOP_SECONDS >= PAUSE_SECONDS) pauseFrames += run;
      }
      run = 0;
      voicedFrames += 1;
      if (first < 0) first = i;
      last = i;
    } else {
      run += 1;
    }
  }
  const spanFrames = first < 0 ? 0 : last - first + 1;
  return {
    voicedSeconds: voicedFrames * HOP_SECONDS,
    pauseSeconds: pauseFrames * HOP_SECONDS,
    pauseCount,
    longestPauseSeconds: longestPauseFrames * HOP_SECONDS,
    spanSeconds: spanFrames * HOP_SECONDS,
    energy,
    peak: peakOf(energy),
  };
}

/** 粗略音节数：用于按发音长度分配原音里的词边界 */
function countSyllables(word) {
  const clean = word.toLowerCase().replace(/[^a-z]/g, '');
  if (!clean) return 1;
  const groups = clean.match(/[aeiouy]+/g);
  let count = groups ? groups.length : 1;
  if (clean.endsWith('e') && !clean.endsWith('le') && count > 1) count -= 1;
  return Math.max(1, count);
}

/**
 * 按音节比例估计每个词在原音中的帧区间，并用能量低谷把边界吸附到词间/标点停顿处。
 * 这只是对齐用的近似边界，不要求精确到音素。
 */
function buildWordSpans(text, frameCount, energy) {
  const tokens = [...String(text || '').matchAll(/[A-Za-z]+(?:['’-][A-Za-z]+)*/g)];
  if (!tokens.length || frameCount <= 0) return [];
  const weights = tokens.map((match) => countSyllables(match[0]) + 0.4);
  const total = weights.reduce((sum, weight) => sum + weight, 0);
  const radius = Math.round(0.28 / HOP_SECONDS);
  const spans = [];
  let acc = 0;
  let cursor = 0;
  for (let i = 0; i < tokens.length; i += 1) {
    acc += weights[i] / total;
    const isLast = i === tokens.length - 1;
    const remaining = tokens.length - i - 1;
    let end = isLast ? frameCount : Math.round(acc * frameCount);
    if (remaining > 0) end = Math.min(end, frameCount - remaining);
    end = Math.max(cursor + 1, end);
    if (!isLast && energy?.length) {
      let quiet = end;
      let quietEnergy = Number.POSITIVE_INFINITY;
      const from = Math.max(cursor + 1, end - radius);
      const to = Math.min(frameCount - remaining, end + radius);
      for (let f = from; f <= to; f += 1) {
        const value = energy[f] ?? Number.POSITIVE_INFINITY;
        if (value < quietEnergy) {
          quietEnergy = value;
          quiet = f;
        }
      }
      end = Math.max(cursor + 1, quiet);
    }
    end = Math.min(end, frameCount);
    spans.push({
      word: tokens[i][0],
      index: tokens[i].index,
      start: cursor,
      end,
    });
    cursor = end;
  }
  return spans;
}

/** 沿 DTW 路径统计每个词的对齐代价与覆盖率，给出逐词听感 */
function analyzeWords(text, referenceFrames, referenceEnergy, path) {
  const spans = buildWordSpans(text, referenceFrames.length, referenceEnergy);
  if (!spans.length || !path.length) return { words: [], weakWords: [] };
  const sorted = path.map((step) => step.c).sort((a, b) => a - b);
  const median = Math.max(sorted[Math.floor(sorted.length / 2)] || 0.01, 0.01);
  const buckets = spans.map(() => []);
  let spanIndex = 0;
  for (let k = 0; k < path.length; k += 1) {
    const step = path[k];
    while (spanIndex < spans.length && step.r >= spans[spanIndex].end) spanIndex += 1;
    if (spanIndex >= spans.length) break;
    if (step.r >= spans[spanIndex].start) buckets[spanIndex].push(step);
  }
  const words = [];
  spans.forEach((span, index) => {
    if (span.end <= span.start) return;
    const clean = span.word.replace(/[^A-Za-z]/g, '');
    const steps = buckets[index];
    if (!steps.length) {
      words.push({ word: span.word, index, level: 'miss', reason: '没有听到这个词', ratio: 2 });
      return;
    }
    const costs = steps.map((step) => step.c).sort((a, b) => a - b);
    const wordCost = costs[Math.floor(costs.length / 2)] || 0;
    const ratio = wordCost / median;
    const refSpan = span.end - span.start;
    const density = new Set(steps.map((step) => step.s)).size / refSpan;
    let level = 'good';
    let reason = '贴近原音';
    if (refSpan >= 3 && density < 0.5) {
      level = 'miss';
      reason = '可能漏读或读得太轻';
    } else if (ratio >= 1.8 && clean.length >= 3) {
      level = 'bad';
      reason = '发音偏差较大';
    } else if (ratio >= 1.45) {
      level = 'warn';
      reason = '发音不够清晰';
    }
    words.push({ word: span.word, index, level, reason, ratio: Number(ratio.toFixed(2)) });
  });
  const weakWords = words
    .filter((word) => word.level !== 'good' && word.word.replace(/[^A-Za-z]/g, '').length >= 2)
    .sort((a, b) => (b.ratio || 0) - (a.ratio || 0))
    .slice(0, 4);
  return { words, weakWords };
}

/** 读取某位学员的历史音色基线（距离中位数），没有则返回 null */
export function getSpeakerBaseline(key) {
  if (!key || typeof localStorage === 'undefined') return null;
  try {
    const data = JSON.parse(localStorage.getItem(BASELINE_KEY) || '{}');
    const list = data[key];
    if (!Array.isArray(list)) return null;
    const values = list.filter((value) => Number.isFinite(value)).sort((a, b) => a - b);
    if (!values.length) return null;
    return values[Math.floor(values.length / 2)];
  } catch {
    return null;
  }
}

/** 记录一次有效朗读的音色距离，供后续评分按个人基线校准 */
export function rememberSpeakerDistance(key, distance) {
  if (!key || !Number.isFinite(distance) || typeof localStorage === 'undefined') return;
  try {
    const data = JSON.parse(localStorage.getItem(BASELINE_KEY) || '{}');
    const list = Array.isArray(data[key]) ? data[key].filter((value) => Number.isFinite(value)) : [];
    list.push(Number(distance.toFixed(3)));
    data[key] = list.slice(-BASELINE_MAX);
    localStorage.setItem(BASELINE_KEY, JSON.stringify(data));
  } catch {
    // localStorage 不可用时静默降级，不影响本次评分
  }
}

/**
 * 生成一句整句朗读评价，先肯定读得好的部分，再点出需要再练的词。
 */
function buildSummary({ score, pronunciation, fluency, completeness, paceRatio, volume, weakWords }) {
  const parts = [];
  if (completeness < 0.6) parts.push(volume < 0.4 ? '声音偏小，系统没听完整' : '这次只读了一部分');
  else if (completeness < 0.85) parts.push('整句基本读完，但比原音短一些');
  else parts.push('整句读得完整');
  if (fluency >= 0.8) parts.push('停顿很少，节奏连贯');
  else if (fluency >= 0.5) parts.push('中间有一些停顿');
  else parts.push('卡顿比较明显，先跟着原音找节奏');
  if (pronunciation >= 0.75) parts.push('发音和原音很贴近');
  else if (pronunciation >= 0.5) parts.push('大部分词发音清楚');
  else parts.push('有些词和原音差别较大');
  if (paceRatio > 1.45) parts.push('整体比原音慢');
  else if (paceRatio < 0.7) parts.push('整体比原音快');
  if (volume < 0.4) parts.push('声音还可以再大一点');
  let summary = `${parts.join('，')}。`;
  if (weakWords?.length) {
    summary += `可以重点跟读：${weakWords.slice(0, 3).map((word) => word.word).join('、')}。`;
  }
  if (score >= 85) summary += '保持这个状态。';
  return summary;
}

/**
 * 用已经解码好的 8kHz 单声道样本打分（供单元自测复用，页面走 scorePronunciation）。
 *
 * @param {Float32Array} referenceSamples 原音
 * @param {Float32Array} recordedSamples 学员录音
 * @param {{text?:string, baselineDistance?:number}} [options] 原句文本与个人音色基线
 */
export function scoreSamples(referenceSamples, recordedSamples, options = {}) {
  const fail = (reason) => ({ ok: false, score: 0, tips: [], reason });

  const recordedEnergy = frameEnergy(recordedSamples);
  const referenceEnergy = frameEnergy(referenceSamples);
  const recordedBounds = voiceBounds(recordedEnergy, recordedSamples.length);
  const referenceBounds = voiceBounds(referenceEnergy, referenceSamples.length);
  if (!recordedBounds || !referenceBounds) {
    return fail('no-speech');
  }

  const recorded = recordedSamples.subarray(recordedBounds[0], recordedBounds[1]);
  const reference = referenceSamples.subarray(referenceBounds[0], referenceBounds[1]);

  const recordedStats = speechStats(recorded);
  if (recordedStats.voicedSeconds < MIN_VOICED_SECONDS) {
    return fail('too-short');
  }
  const referenceStats = speechStats(reference);

  // 1) 流畅度：只统计 ≥400ms 的空档，占比到 32% 才开始扣分，读到一大半才扣满
  const pauseRatio = recordedStats.pauseSeconds / Math.max(0.001, recordedStats.voicedSeconds);
  const fluency = 1 - clamp01((pauseRatio - 0.32) / 0.73);

  // 2) 完整度：只比值不比起止时间，±25% 以内都算读完；明显偏短才压分
  const durationRatio = recordedStats.voicedSeconds / Math.max(0.001, referenceStats.voicedSeconds);
  let completeness;
  if (durationRatio < 0.75) {
    completeness = clamp01((durationRatio - 0.5) / 0.25);
  } else if (durationRatio > 1.5) {
    completeness = clamp01(1 - (durationRatio - 1.5) / 1);
  } else {
    completeness = 1;
  }

  // 3) 发音接近度：频谱走势相似度 + 个人音色基线校准
  const referenceFrames = normalizeFrames(mfccFrames(reference));
  const recordedFrames = normalizeFrames(mfccFrames(recorded));
  const alignment = dtwAlign(referenceFrames, recordedFrames);
  const distance = alignment ? alignment.distance : Number.POSITIVE_INFINITY;
  const baseline = Number(options.baselineDistance);
  let pronunciation;
  let personalized = false;
  if (Number.isFinite(distance)) {
    const absolute = clamp01(1 - distance / DISTANCE_ZERO);
    if (Number.isFinite(baseline) && baseline > 0) {
      personalized = true;
      const ratio = distance / Math.max(0.6, baseline);
      const personal = clamp01(1 - Math.max(0, ratio - 1.35) / 0.9);
      pronunciation = clamp01(absolute * 0.55 + personal * 0.45);
    } else {
      pronunciation = absolute;
    }
  } else {
    pronunciation = 0.6;
  }

  // 4) 语速：整句跨度与原音比值，0.85~1.4 倍之间满分
  const paceRatio = recordedStats.spanSeconds / Math.max(0.001, referenceStats.spanSeconds);
  let pace;
  if (paceRatio < 0.85) {
    pace = clamp01((paceRatio - 0.5) / 0.35);
  } else if (paceRatio > 1.4) {
    pace = clamp01(1 - (paceRatio - 1.4) / 0.8);
  } else {
    pace = 1;
  }

  const wordCount = (String(options.text || '').match(/[A-Za-z]+(?:['’-][A-Za-z]+)*/g) || []).length;
  const wpm = wordCount ? Math.round((wordCount * 60) / Math.max(0.3, recordedStats.spanSeconds)) : 0;
  const referenceWpm = wordCount ? Math.round((wordCount * 60) / Math.max(0.3, referenceStats.spanSeconds)) : 0;

  // 5) 音量：以录音说话段的声压级为准，太小提示靠近麦克风
  const volumeDb = 20 * Math.log10(Math.max(rms(recorded), 1e-6));
  const volume = clamp01((volumeDb + 48) / 30);

  let score = Math.round(100 * clamp01(
    WEIGHT_PRONUNCIATION * pronunciation
    + WEIGHT_FLUENCY * fluency
    + WEIGHT_COMPLETE * completeness
    + WEIGHT_PACE * pace
    + WEIGHT_VOLUME * volume
  ));
  const wordAnalysis = alignment && options.text
    ? analyzeWords(options.text, referenceFrames, referenceStats.energy, alignment.path)
    : { words: [], weakWords: [] };
  const summary = buildSummary({
    score, pronunciation, fluency, completeness, paceRatio, volume, weakWords: wordAnalysis.weakWords,
  });
  const tips = [];
  // 只读半句、声音过小直接压分，避免「漏读也拿高分」
  if (completeness < 0.35) {
    score = Math.min(score, 45);
    tips.push('好像没读完，从头把整句读完');
  } else if (completeness < 0.7) {
    score = Math.min(score, 65);
    tips.push('比原音短了不少，注意别漏词');
  }
  if (volume < 0.25) {
    score = Math.min(score, 55);
    tips.push('声音太小，靠近麦克风大声一点');
  } else if (volume < 0.55) {
    tips.push('可以再大声一点，录音会更清楚');
  }
  if (pronunciation < 0.25) {
    score = Math.min(score, 60);
    tips.push('和原音差得比较多，再听一遍原音跟着读');
  }
  if (fluency < 0.5) tips.push('中间停顿偏多，试着连贯地读下来');
  if (paceRatio > 1.45) tips.push('整体节奏比原音慢，试着跟紧一点');
  else if (paceRatio < 0.7) tips.push('读得比原音快很多，注意把每个词读完整');
  if (wordAnalysis.words.filter((word) => word.level === 'miss').length >= 2) {
    tips.push('有单词没读清楚，跟着原音逐词读一遍');
  }
  if (score >= 85) tips.push('读得完整又连贯，保持这个节奏');

  const timbre = Math.round(pronunciation * 100);
  return {
    ok: true,
    score,
    summary,
    completeness: Math.round(completeness * 100),
    fluency: Math.round(fluency * 100),
    volume: Math.round(volume * 100),
    timbre,
    pronunciation: timbre,
    pace: Math.round(pace * 100),
    wpm,
    referenceWpm,
    spokenSeconds: Math.round(recordedStats.spanSeconds * 10) / 10,
    referenceSeconds: Math.round(referenceStats.spanSeconds * 10) / 10,
    pauseCount: recordedStats.pauseCount,
    longestPause: Math.round(recordedStats.longestPauseSeconds * 10) / 10,
    words: wordAnalysis.words,
    weakWords: wordAnalysis.weakWords,
    personalized,
    distance: Number.isFinite(distance) ? Number(distance.toFixed(3)) : null,
    tips,
  };
}

/**
 * 给一次跟读录音打分。
 *
 * @param {Blob} recordedBlob 录音
 * @param {Blob|string|ArrayBuffer} reference 原音（Blob 或音频地址）
 * @param {{text?:string, baselineDistance?:number}} [options] 原句文本与个人音色基线
 * @returns {Promise<object>}
 */
export async function scorePronunciation(recordedBlob, reference, options = {}) {
  let recorded;
  let target;
  try {
    [recorded, target] = await Promise.all([loadSamples(recordedBlob), loadSamples(reference)]);
  } catch {
    return { ok: false, score: 0, completeness: 0, fluency: 0, volume: 0, timbre: 0, tips: [], reason: 'audio-unreadable' };
  }
  return scoreSamples(target, recorded, options);
}

/** 分数档位（用于配色与文案） */
export function scoreLevel(score) {
  if (score >= 85) return { key: 'great', label: '很棒' };
  if (score >= 70) return { key: 'good', label: '不错' };
  if (score >= 60) return { key: 'pass', label: '及格' };
  return { key: 'retry', label: '再试一次' };
}
