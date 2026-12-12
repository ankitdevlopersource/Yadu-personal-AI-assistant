// Safe offline arithmetic evaluator (recursive descent, zero eval/Function)
// and deterministic unit converter.

export function evaluateMathExpression(raw: string): number | null {
  const cleaned = raw
    .replace(/×/g, '*')
    .replace(/÷/g, '/')
    .replace(/\^/g, '**')
    .replace(/[^\d+\-*/().%\s]/g, '')
    .trim();
  if (!cleaned) return null;

  let pos = 0;

  function skipWs() {
    while (pos < cleaned.length && /\s/.test(cleaned[pos])) pos++;
  }

  function parseExpression(): number | null {
    let left = parseTerm();
    if (left === null) return null;
    while (true) {
      skipWs();
      const ch = cleaned[pos];
      if (ch === '+' || ch === '-') {
        pos++;
        const right = parseTerm();
        if (right === null) return null;
        left = ch === '+' ? left + right : left - right;
      } else {
        break;
      }
    }
    return left;
  }

  function parseTerm(): number | null {
    let left = parseFactor();
    if (left === null) return null;
    while (true) {
      skipWs();
      if (cleaned.slice(pos, pos + 2) === '**') {
        pos += 2;
        const right = parseFactor();
        if (right === null) return null;
        left = Math.pow(left, right);
        continue;
      }
      const ch = cleaned[pos];
      if (ch === '*' || ch === '/' || ch === '%') {
        pos++;
        const right = parseFactor();
        if (right === null) return null;
        if ((ch === '/' || ch === '%') && right === 0) return null;
        left = ch === '*' ? left * right : ch === '/' ? left / right : left % right;
      } else {
        break;
      }
    }
    return left;
  }

  function parseFactor(): number | null {
    skipWs();
    if (cleaned[pos] === '+' || cleaned[pos] === '-') {
      const sign = cleaned[pos] === '-' ? -1 : 1;
      pos++;
      const inner = parseFactor();
      return inner === null ? null : sign * inner;
    }
    if (cleaned[pos] === '(') {
      pos++;
      const inner = parseExpression();
      skipWs();
      if (cleaned[pos] !== ')') return null;
      pos++;
      return inner;
    }
    const start = pos;
    let sawDot = false;
    while (pos < cleaned.length) {
      const c = cleaned[pos];
      if (c >= '0' && c <= '9') {
        pos++;
      } else if (c === '.' && !sawDot) {
        sawDot = true;
        pos++;
      } else {
        break;
      }
    }
    if (pos === start) return null;
    const num = Number(cleaned.slice(start, pos));
    return Number.isFinite(num) ? num : null;
  }

  const res = parseExpression();
  skipWs();
  if (res === null || pos !== cleaned.length || !Number.isFinite(res)) return null;
  return Math.round(res * 1e6) / 1e6;
}

export interface UnitConversionResult {
  value: number;
  fromUnit: string;
  toUnit: string;
  formatted: string;
}

const LENGTH_TO_METERS: Record<string, { factor: number; code: string }> = {
  km: { factor: 1000, code: 'km' },
  kilometer: { factor: 1000, code: 'km' },
  kilometers: { factor: 1000, code: 'km' },
  m: { factor: 1, code: 'm' },
  meter: { factor: 1, code: 'm' },
  meters: { factor: 1, code: 'm' },
  cm: { factor: 0.01, code: 'cm' },
  mile: { factor: 1609.344, code: 'mi' },
  miles: { factor: 1609.344, code: 'mi' },
  mi: { factor: 1609.344, code: 'mi' },
  ft: { factor: 0.3048, code: 'ft' },
  foot: { factor: 0.3048, code: 'ft' },
  feet: { factor: 0.3048, code: 'ft' },
  inch: { factor: 0.0254, code: 'in' },
  inches: { factor: 0.0254, code: 'in' },
};

const MASS_TO_KG: Record<string, { factor: number; code: string }> = {
  kg: { factor: 1, code: 'kg' },
  kilogram: { factor: 1, code: 'kg' },
  kilograms: { factor: 1, code: 'kg' },
  g: { factor: 0.001, code: 'g' },
  gram: { factor: 0.001, code: 'g' },
  grams: { factor: 0.001, code: 'g' },
  lb: { factor: 0.45359237, code: 'lb' },
  lbs: { factor: 0.45359237, code: 'lb' },
  pound: { factor: 0.45359237, code: 'lb' },
  pounds: { factor: 0.45359237, code: 'lb' },
};

export function parseAndConvertText(input: string): UnitConversionResult | null {
  const match = input
    .toLowerCase()
    .match(/(\d+(?:\.\d+)?)\s*([a-z°]+)\s+(?:to|in|into)\s+([a-z°]+)/i);
  if (!match) return null;

  const amount = parseFloat(match[1]);
  const fromRaw = match[2].replace(/^°/, '');
  const toRaw = match[3].replace(/^°/, '');
  if (!Number.isFinite(amount)) return null;

  if ((fromRaw === 'c' || fromRaw === 'celsius') && (toRaw === 'f' || toRaw === 'fahrenheit')) {
    const out = Math.round(((amount * 9) / 5 + 32) * 100) / 100;
    return { value: out, fromUnit: '°C', toUnit: '°F', formatted: `${amount}°C is ${out}°F` };
  }
  if ((fromRaw === 'f' || fromRaw === 'fahrenheit') && (toRaw === 'c' || toRaw === 'celsius')) {
    const out = Math.round((((amount - 32) * 5) / 9) * 100) / 100;
    return { value: out, fromUnit: '°F', toUnit: '°C', formatted: `${amount}°F is ${out}°C` };
  }

  const lenFrom = LENGTH_TO_METERS[fromRaw];
  const lenTo = LENGTH_TO_METERS[toRaw];
  if (lenFrom && lenTo) {
    const out = Math.round(((amount * lenFrom.factor) / lenTo.factor) * 1000) / 1000;
    return {
      value: out,
      fromUnit: lenFrom.code,
      toUnit: lenTo.code,
      formatted: `${amount} ${lenFrom.code} is ${out} ${lenTo.code}`,
    };
  }

  const massFrom = MASS_TO_KG[fromRaw];
  const massTo = MASS_TO_KG[toRaw];
  if (massFrom && massTo) {
    const out = Math.round(((amount * massFrom.factor) / massTo.factor) * 1000) / 1000;
    return {
      value: out,
      fromUnit: massFrom.code,
      toUnit: massTo.code,
      formatted: `${amount} ${massFrom.code} is ${out} ${massTo.code}`,
    };
  }

  return null;
}
