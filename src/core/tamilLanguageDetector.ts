const TAMIL_UNICODE_RANGE = /[\u0B80-\u0BFF]+/;
const EXPLICIT_TAMIL_CODES = new Set(['ta', 'tam', 'ta-in', 'ta_in', 'ta-lk', 'ta_lk', 'ta-sg', 'ta-my']);
const TAMIL_TITLE_TOKEN_REGEX =
  /(?:^|[\s._\-[\](){}/+|])(tamil|tam|ta-in|ta_in|தமிழ்|tamil\s*dubbed|tam\s*dub)(?:$|[\s._\-[\](){}/+|])/i;
const TAMIL_DUB_REGEX = /(tamil\s*dubbed|tamil\s*dub|tam\s*dub|dubbed\s+in\s+tamil|தமிழ்\s*டப்)/i;
const MULTI_AUDIO_REGEX =
  /(?:^|[\s._\-[\](){}/+|])(multi[\s._-]*audio|multi[\s._-]*lang(?:uage)?|multi)(?:$|[\s._\-[\](){}/+|])/i;
const DUAL_AUDIO_REGEX = /(?:^|[\s._\-[\](){}/+|])(dual[\s._-]*audio|dual)(?:$|[\s._\-[\](){}/+|])/i;

const OTHER_LANG_TOKENS: Array<[string, RegExp]> = [
  ['te', /(?:^|[\s._\-[\](){}/+|])(telugu|tel|te-in|te_in|తెలుగు)(?:$|[\s._\-[\](){}/+|])/i],
  ['ml', /(?:^|[\s._\-[\](){}/+|])(malayalam|mal|ml-in|ml_in|മലയാളം)(?:$|[\s._\-[\](){}/+|])/i],
  ['kn', /(?:^|[\s._\-[\](){}/+|])(kannada|kan|kn-in|kn_in|ಕನ್ನಡ)(?:$|[\s._\-[\](){}/+|])/i],
  ['hi', /(?:^|[\s._\-[\](){}/+|])(hindi|hin|hi-in|hi_in|हिन्दी|हिंदी)(?:$|[\s._\-[\](){}/+|])/i],
  ['en', /(?:^|[\s._\-[\](){}/+|])(english|eng|en-us|en-gb|en-in)(?:$|[\s._\-[\](){}/+|])/i],
  ['ja', /(?:^|[\s._\-[\](){}/+|])(japanese|jpn|jap|ja-jp)(?:$|[\s._\-[\](){}/+|])/i],
  ['ko', /(?:^|[\s._\-[\](){}/+|])(korean|kor|ko-kr)(?:$|[\s._\-[\](){}/+|])/i],
  ['bn', /(?:^|[\s._\-[\](){}/+|])(bengali|bangla|ben)(?:$|[\s._\-[\](){}/+|])/i],
  ['mr', /(?:^|[\s._\-[\](){}/+|])(marathi|mar)(?:$|[\s._\-[\](){}/+|])/i],
  ['pa', /(?:^|[\s._\-[\](){}/+|])(punjabi|pan)(?:$|[\s._\-[\](){}/+|])/i],
  ['gu', /(?:^|[\s._\-[\](){}/+|])(gujarati|guj)(?:$|[\s._\-[\](){}/+|])/i],
  ['ur', /(?:^|[\s._\-[\](){}/+|])(urdu|urd)(?:$|[\s._\-[\](){}/+|])/i],
  ['fr', /(?:^|[\s._\-[\](){}/+|])(french|fra|fre)(?:$|[\s._\-[\](){}/+|])/i],
  ['es', /(?:^|[\s._\-[\](){}/+|])(spanish|spa|espanol|español)(?:$|[\s._\-[\](){}/+|])/i],
  ['de', /(?:^|[\s._\-[\](){}/+|])(german|deu|ger|deutsch)(?:$|[\s._\-[\](){}/+|])/i],
  ['it', /(?:^|[\s._\-[\](){}/+|])(italian|ita)(?:$|[\s._\-[\](){}/+|])/i],
  ['pt', /(?:^|[\s._\-[\](){}/+|])(portuguese|por)(?:$|[\s._\-[\](){}/+|])/i],
  ['ru', /(?:^|[\s._\-[\](){}/+|])(russian|rus)(?:$|[\s._\-[\](){}/+|])/i],
  ['ar', /(?:^|[\s._\-[\](){}/+|])(arabic|ara)(?:$|[\s._\-[\](){}/+|])/i],
  ['zh', /(?:^|[\s._\-[\](){}/+|])(chinese|mandarin|cantonese|zho|chi)(?:$|[\s._\-[\](){}/+|])/i],
  ['th', /(?:^|[\s._\-[\](){}/+|])(thai|tha)(?:$|[\s._\-[\](){}/+|])/i],
  ['tr', /(?:^|[\s._\-[\](){}/+|])(turkish|tur)(?:$|[\s._\-[\](){}/+|])/i],
  ['id', /(?:^|[\s._\-[\](){}/+|])(indonesian|ind)(?:$|[\s._\-[\](){}/+|])/i],
];

const UNDETERMINED_CODES = new Set(['und', 'unk', 'unknown', 'none', 'null', 'n/a', 'zxx', 'mis', 'qaa', 'mul']);
const URL_NOISE_REGEX =
  /(https?:\/\/\S+|www\.\S+|t\.me\/\S+|@\S+|\b[a-z0-9-]+\.(?:com|net|org|in|io|me|to|tv|site|xyz|cc|live|app|ws|pro|co|uk|club|info|vip|lol|cfd|icu)\b)/gi;

const TANGLISH_ALIASES: Record<string, string[]> = {
  padam: ['movie', 'film', 'tamil'],
  tamizh: ['tamil'],
  thamizh: ['tamil'],
  pudhu: ['new', 'latest'],
  puthiya: ['new', 'latest'],
  pazhaya: ['classic', 'old'],
  peyi: ['horror'],
  pey: ['horror'],
  nagaichuvai: ['comedy'],
  kathal: ['romance', 'love'],
  kaadhal: ['romance', 'love'],
  sandai: ['action'],
  thodargal: ['series'],
  kulanthai: ['kids', 'animation'],
  thala: ['ajith'],
  thalapathy: ['vijay'],
  superstar: ['rajinikanth'],
  ulaganayagan: ['kamal haasan'],
  isaipuyal: ['a.r. rahman'],
  naa: ['tamil'],
  vetri: ['vetrimaaran'],
  loki: ['lokesh kanagaraj'],
};

const LANGUAGE_NAMES: Record<string, string> = {
  ta: 'Tamil',
  te: 'Telugu',
  ml: 'Malayalam',
  kn: 'Kannada',
  hi: 'Hindi',
  en: 'English',
  ja: 'Japanese',
  ko: 'Korean',
  bn: 'Bengali',
  mr: 'Marathi',
  pa: 'Punjabi',
  gu: 'Gujarati',
  ur: 'Urdu',
  fr: 'French',
  es: 'Spanish',
  de: 'German',
  it: 'Italian',
  pt: 'Portuguese',
  ru: 'Russian',
  ar: 'Arabic',
  zh: 'Chinese',
  th: 'Thai',
  tr: 'Turkish',
  id: 'Indonesian',
};

export const TamilLanguageDetector = {
  isUndeterminedCode(code?: string | null): boolean {
    if (!code || !code.trim()) return true;
    return UNDETERMINED_CODES.has(code.trim().toLowerCase());
  },

  isTamilCode(code?: string | null): boolean {
    if (!code || !code.trim()) return false;
    const n = code.trim().toLowerCase();
    return (
      EXPLICIT_TAMIL_CODES.has(n) ||
      n === 'tamil' ||
      n === 'தமிழ்' ||
      n.startsWith('ta-') ||
      n.startsWith('ta_')
    );
  },

  containsTamilUnicode(text?: string | null): boolean {
    return !!text && TAMIL_UNICODE_RANGE.test(text);
  },

  hasTamilTitleHint(text?: string | null): boolean {
    if (!text || !text.trim()) return false;
    return (
      this.containsTamilUnicode(text) ||
      TAMIL_TITLE_TOKEN_REGEX.test(text) ||
      TAMIL_DUB_REGEX.test(text)
    );
  },

  hasTamilDubHint(text?: string | null): boolean {
    return !!text && TAMIL_DUB_REGEX.test(text);
  },

  isMultiAudioLabel(text?: string | null): boolean {
    return !!text && MULTI_AUDIO_REGEX.test(text);
  },

  isDualAudioLabel(text?: string | null): boolean {
    return !!text && DUAL_AUDIO_REGEX.test(text);
  },

  normalizeLanguageCode(raw?: string | null): string | null {
    if (this.isUndeterminedCode(raw)) return null;
    const t = raw!.trim().toLowerCase();
    if (this.isTamilCode(t)) return 'ta';
    if (['te', 'tel', 'telugu'].includes(t) || t.startsWith('te-') || t.startsWith('te_')) return 'te';
    if (['ml', 'mal', 'malayalam'].includes(t) || t.startsWith('ml-') || t.startsWith('ml_')) return 'ml';
    if (['kn', 'kan', 'kannada'].includes(t) || t.startsWith('kn-') || t.startsWith('kn_')) return 'kn';
    if (['hi', 'hin', 'hindi'].includes(t) || t.startsWith('hi-') || t.startsWith('hi_')) return 'hi';
    if (['en', 'eng', 'english'].includes(t) || t.startsWith('en-') || t.startsWith('en_')) return 'en';
    if (['ja', 'jp', 'jpn', 'japanese'].includes(t) || t.startsWith('ja-') || t.startsWith('ja_')) return 'ja';
    if (['ko', 'kor', 'korean'].includes(t) || t.startsWith('ko-') || t.startsWith('ko_')) return 'ko';
    if (['bn', 'ben', 'bengali', 'bangla'].includes(t) || t.startsWith('bn-')) return 'bn';
    if (['mr', 'mar', 'marathi'].includes(t) || t.startsWith('mr-')) return 'mr';
    if (['pa', 'pan', 'punjabi'].includes(t) || t.startsWith('pa-')) return 'pa';
    if (['gu', 'guj', 'gujarati'].includes(t) || t.startsWith('gu-')) return 'gu';
    if (['ur', 'urd', 'urdu'].includes(t) || t.startsWith('ur-')) return 'ur';
    if (['fr', 'fra', 'fre', 'french'].includes(t) || t.startsWith('fr-')) return 'fr';
    if (['es', 'spa', 'spanish'].includes(t) || t.startsWith('es-')) return 'es';
    if (['de', 'deu', 'ger', 'german'].includes(t) || t.startsWith('de-')) return 'de';
    if (['it', 'ita', 'italian'].includes(t) || t.startsWith('it-')) return 'it';
    if (['pt', 'por', 'portuguese'].includes(t) || t.startsWith('pt-')) return 'pt';
    if (['ru', 'rus', 'russian'].includes(t) || t.startsWith('ru-')) return 'ru';
    if (['ar', 'ara', 'arabic'].includes(t) || t.startsWith('ar-')) return 'ar';
    if (['zh', 'zho', 'chi', 'chinese'].includes(t) || t.startsWith('zh-')) return 'zh';
    if (['th', 'tha', 'thai'].includes(t) || t.startsWith('th-')) return 'th';
    if (['tr', 'tur', 'turkish'].includes(t) || t.startsWith('tr-')) return 'tr';
    if (['id', 'ind', 'indonesian'].includes(t) || t.startsWith('id-')) return 'id';
    const short = t.split('-')[0].split('_')[0].slice(0, 3);
    return this.isUndeterminedCode(short) ? null : short;
  },

  sanitizeTrackLabel(raw?: string | null): string {
    if (!raw) return '';
    return raw
      .replace(URL_NOISE_REGEX, ' ')
      .replace(/\s+/g, ' ')
      .replace(/^[\s\-_|.[\]()]+|[\s\-_|.[\]()]+$/g, '');
  },

  extractLanguagesFromLabel(text?: string | null): string[] {
    if (!text || !text.trim()) return [];
    const cleaned = this.sanitizeTrackLabel(text);
    const found = new Set<string>();
    if (this.hasTamilTitleHint(cleaned)) found.add('ta');
    for (const [code, regex] of OTHER_LANG_TOKENS) {
      if (regex.test(cleaned)) found.add(code);
    }
    return Array.from(found);
  },

  displayLanguageName(code: string): string {
    const norm = this.normalizeLanguageCode(code);
    if (!norm) return 'Unknown';
    return LANGUAGE_NAMES[norm] ?? norm.toUpperCase();
  },

  expandSearchQuery(rawQuery: string): string[] {
    const cleaned = rawQuery.trim();
    if (!cleaned) return [];
    const variants = new Set<string>([cleaned]);
    const lower = cleaned.toLowerCase();
    const tokens = lower.split(/\s+/).filter(Boolean);
    for (const token of tokens) {
      const aliases = TANGLISH_ALIASES[token];
      if (aliases) {
        for (const rep of aliases) {
          variants.add(lower.replace(token, rep));
        }
      }
    }
    const simplified = lower
      .replace(/zh/g, 'l')
      .replace(/th/g, 't')
      .replace(/aa/g, 'a')
      .replace(/ee/g, 'i')
      .replace(/oo/g, 'u');
    if (simplified !== lower) variants.add(simplified);
    return Array.from(variants);
  },
};
