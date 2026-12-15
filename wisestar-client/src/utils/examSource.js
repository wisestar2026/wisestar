/**
 * 阅读/完形内容来源解析：从 source 文案中提取「是否中考真题 / 年份 / 省份」。
 *
 * 真题来源形如「2019年陕西中考真题·阅读理解」「2021年安徽中考真题」；
 * 真题必须同时带年份和省份。教材/原创/改编/模拟/听力等来源统一视为非真题。
 */
export function examMeta(source) {
  const text = String(source || '');
  const yearMatch = text.match(/(19|20)\d{2}/);
  const provinceMatch = text.match(/(?:^|[年\s])([\u4e00-\u9fa5]{2,4})(?:省|市)?中考/);
  const isExam = /中考|真题/.test(text)
    && !/教材|原创|教案|测试卷|知识清单|听力|模拟|改编|预测|押题/.test(text)
    && Boolean(yearMatch)
    && Boolean(provinceMatch);
  return {
    isExam,
    year: yearMatch ? yearMatch[0] : '',
    province: provinceMatch ? provinceMatch[1].replace(/[省市]$/, '') : '',
  };
}

/** 从文章列表汇总省份/年份筛选选项（去空、去重、年份倒序）。 */
export function examOptions(list) {
  const provinces = new Set();
  const years = new Set();
  (list || []).forEach((item) => {
    const meta = examMeta(item.source);
    if (!meta.isExam) return;
    if (meta.province) provinces.add(meta.province);
    if (meta.year) years.add(meta.year);
  });
  return {
    provinces: [...provinces].sort((a, b) => a.localeCompare(b, 'zh-CN')),
    years: [...years].sort((a, b) => Number(b) - Number(a)),
  };
}

/** 按「全部/只看真题 + 省份 + 年份」过滤文章。 */
export function filterByExam(list, { mode, province, year } = {}) {
  return (list || []).filter((item) => {
    const meta = examMeta(item.source);
    if (mode === 'exam' && !meta.isExam) return false;
    if (province && meta.province !== province) return false;
    if (year && meta.year !== year) return false;
    return true;
  });
}
