// Deterministic Smart Mathematics & Unit Conversion Engine (Zero LLM token usage)
// Supports: arithmetic, scientific functions, percentages, exact fractions,
// linear & quadratic algebra, polynomial calculus (derivatives & definite integrals),
// and deterministic unit conversions.

export interface SmartMathSolution {
  category:
    | 'arithmetic'
    | 'percentage'
    | 'fraction'
    | 'linear_equation'
    | 'quadratic_equation'
    | 'derivative'
    | 'integral'
    | 'scientific';
  shortAnswer: string;
  explanationEn: string;
  explanationHi: string;
}

function formatNum(value: number): string {
  const rounded = Math.round(value * 1e6) / 1e6;
  if (Math.abs(rounded) < 1e-9) return '0';
  if (Number.isInteger(rounded)) return String(rounded);
  return String(Number(rounded.toFixed(4)));
}

function gcd(a: number, b: number): number {
  let x = Math.abs(Math.round(a));
  let y = Math.abs(Math.round(b));
  while (y !== 0) {
    const t = y;
    y = x % y;
    x = t;
  }
  return x || 1;
}

function factorial(n: number): number | null {
  if (!Number.isInteger(n) || n < 0 || n > 20) return null;
  let acc = 1;
  for (let i = 2; i <= n; i++) acc *= i;
  return acc;
}

// Recursive descent evaluator supporting +, -, *, /, %, ^, !, parentheses, constants (pi, e)
// and scientific functions (sin, cos, tan, sqrt, abs, log, ln).
export function evaluateMathExpression(raw: string): number | null {
  const normalized = raw
    .toLowerCase()
    .replace(/×/g, '*')
    .replace(/÷/g, '/')
    .replace(/²/g, '^2')
    .replace(/³/g, '^3')
    .replace(/\bpi\b|π/g, `(${Math.PI})`)
    .replace(/\be\b/g, `(${Math.E})`)
    .replace(/\^/g, '**')
    .replace(/\s+/g, '');

  if (!normalized) return null;
  // Reject unknowns/letters other than allowed function names
  const strippedFns = normalized.replace(/(sin|cos|tan|sqrt|abs|log|ln)/g, '');
  if (/[a-z]/.test(strippedFns)) return null;

  let pos = 0;

  function parseExpression(): number | null {
    let left = parseTerm();
    if (left === null) return null;
    while (pos < normalized.length) {
      const ch = normalized[pos];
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
    let left = parsePower();
    if (left === null) return null;
    while (pos < normalized.length) {
      if (normalized.slice(pos, pos + 2) === '**') break;
      const ch = normalized[pos];
      if (ch === '*' || ch === '/' || ch === '%') {
        pos++;
        const right = parsePower();
        if (right === null) return null;
        if ((ch === '/' || ch === '%') && Math.abs(right) < 1e-12) return null;
        left = ch === '*' ? left * right : ch === '/' ? left / right : left % right;
      } else {
        break;
      }
    }
    return left;
  }

  function parsePower(): number | null {
    const base = parsePostfix();
    if (base === null) return null;
    if (normalized.slice(pos, pos + 2) === '**') {
      pos += 2;
      const exp = parsePower();
      if (exp === null) return null;
      return Math.pow(base, exp);
    }
    return base;
  }

  function parsePostfix(): number | null {
    let val = parseUnary();
    if (val === null) return null;
    while (pos < normalized.length && normalized[pos] === '!') {
      pos++;
      const f = factorial(val);
      if (f === null) return null;
      val = f;
    }
    return val;
  }

  function parseUnary(): number | null {
    if (normalized[pos] === '+' || normalized[pos] === '-') {
      const sign = normalized[pos] === '-' ? -1 : 1;
      pos++;
      const inner = parseUnary();
      return inner === null ? null : sign * inner;
    }
    return parsePrimary();
  }

  function parsePrimary(): number | null {
    if (normalized[pos] === '(') {
      pos++;
      const inner = parseExpression();
      if (normalized[pos] !== ')') return null;
      pos++;
      return inner;
    }

    for (const fn of ['sqrt', 'sin', 'cos', 'tan', 'abs', 'log', 'ln'] as const) {
      if (normalized.startsWith(fn, pos)) {
        pos += fn.length;
        if (normalized[pos] !== '(') return null;
        pos++;
        const arg = parseExpression();
        if (arg === null || normalized[pos] !== ')') return null;
        pos++;
        switch (fn) {
          case 'sqrt':
            return arg < 0 ? null : Math.sqrt(arg);
          case 'sin':
            return Math.sin((arg * Math.PI) / 180);
          case 'cos':
            return Math.cos((arg * Math.PI) / 180);
          case 'tan':
            return Math.tan((arg * Math.PI) / 180);
          case 'abs':
            return Math.abs(arg);
          case 'log':
            return arg <= 0 ? null : Math.log10(arg);
          case 'ln':
            return arg <= 0 ? null : Math.log(arg);
        }
      }
    }

    const start = pos;
    let sawDot = false;
    while (pos < normalized.length) {
      const c = normalized[pos];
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
    const num = Number(normalized.slice(start, pos));
    return Number.isFinite(num) ? num : null;
  }

  const res = parseExpression();
  if (res === null || pos !== normalized.length || !Number.isFinite(res)) return null;
  return Math.round(res * 1e6) / 1e6;
}

function trySolveFraction(raw: string): SmartMathSolution | null {
  const m = raw
    .trim()
    .match(/^(-?\d+)\s*\/\s*(\d+)\s*([+\-*/])\s*(-?\d+)\s*\/\s*(\d+)$/);
  if (!m) return null;
  const n1 = parseInt(m[1], 10);
  const d1 = parseInt(m[2], 10);
  const op = m[3];
  const n2 = parseInt(m[4], 10);
  const d2 = parseInt(m[5], 10);
  if (d1 === 0 || d2 === 0) return null;

  let num = 0;
  let den = 1;
  switch (op) {
    case '+':
      num = n1 * d2 + n2 * d1;
      den = d1 * d2;
      break;
    case '-':
      num = n1 * d2 - n2 * d1;
      den = d1 * d2;
      break;
    case '*':
      num = n1 * n2;
      den = d1 * d2;
      break;
    case '/':
      if (n2 === 0) return null;
      num = n1 * d2;
      den = d1 * n2;
      break;
  }
  if (den < 0) {
    num = -num;
    den = -den;
  }
  const divisor = gcd(num, den);
  const sNum = num / divisor;
  const sDen = den / divisor;
  const fracStr = sDen === 1 ? `${sNum}` : `${sNum}/${sDen}`;
  const decStr = formatNum(sNum / sDen);
  return {
    category: 'fraction',
    shortAnswer: `${fracStr} (${decStr})`,
    explanationEn: `${n1}/${d1} ${op} ${n2}/${d2} = ${fracStr} (decimal ${decStr}).`,
    explanationHi: `${n1}/${d1} ${op} ${n2}/${d2} ka exact answer ${fracStr} (${decStr}) hai.`,
  };
}

function trySolvePercentage(raw: string): SmartMathSolution | null {
  const pctOf = raw.match(/(\d+(?:\.\d+)?)\s*(?:%|percent)\s*(?:of|ka)\s*(\d+(?:\.\d+)?)/i);
  if (pctOf) {
    const p = parseFloat(pctOf[1]);
    const base = parseFloat(pctOf[2]);
    const val = (p / 100) * base;
    const ans = formatNum(val);
    return {
      category: 'percentage',
      shortAnswer: ans,
      explanationEn: `${p}% of ${base} = (${p}/100) × ${base} = ${ans}.`,
      explanationHi: `${base} ka ${p}% = (${p}/100) × ${base} = ${ans} hota hai.`,
    };
  }

  const pctAdjust = raw.match(/(\d+(?:\.\d+)?)\s*([+-])\s*(\d+(?:\.\d+)?)\s*%/);
  if (pctAdjust) {
    const base = parseFloat(pctAdjust[1]);
    const sign = pctAdjust[2] === '-' ? -1 : 1;
    const pct = parseFloat(pctAdjust[3]);
    const delta = (base * pct) / 100;
    const res = base + sign * delta;
    const ans = formatNum(res);
    return {
      category: 'percentage',
      shortAnswer: ans,
      explanationEn: `${base} ${pctAdjust[2]} ${pct}% = ${base} ${pctAdjust[2]} ${formatNum(delta)} = ${ans}.`,
      explanationHi: `${base} ${pctAdjust[2]} ${pct}% = ${ans} hota hai.`,
    };
  }
  return null;
}

// Parse polynomial terms in `x` up to degree 2: returns [c0, c1, c2] where poly = c2*x^2 + c1*x + c0
function parseQuadraticSide(expr: string): [number, number, number] | null {
  let clean = expr
    .toLowerCase()
    .replace(/²/g, '^2')
    .replace(/\s+/g, '')
    .replace(/−/g, '-');
  if (!clean) return null;
  if (!/^[0-9x.+\-^*]+$/.test(clean)) return null;

  // Normalize leading signs so splitting at + / - works cleanly
  if (clean[0] !== '+' && clean[0] !== '-') clean = `+${clean}`;
  const terms = clean.match(/[+-][^+-]+/g);
  if (!terms) return null;

  let c0 = 0;
  let c1 = 0;
  let c2 = 0;

  for (const term of terms) {
    const t = term.replace(/\*/g, '');
    if (t.includes('x^2')) {
      const coeffStr = t.replace('x^2', '');
      const coeff =
        coeffStr === '+' || coeffStr === '' ? 1 : coeffStr === '-' ? -1 : Number(coeffStr);
      if (!Number.isFinite(coeff)) return null;
      c2 += coeff;
    } else if (t.includes('x')) {
      if (t.includes('^')) return null;
      const coeffStr = t.replace('x', '');
      const coeff =
        coeffStr === '+' || coeffStr === '' ? 1 : coeffStr === '-' ? -1 : Number(coeffStr);
      if (!Number.isFinite(coeff)) return null;
      c1 += coeff;
    } else {
      const val = Number(t);
      if (!Number.isFinite(val)) return null;
      c0 += val;
    }
  }
  return [c0, c1, c2];
}

function trySolveEquation(raw: string): SmartMathSolution | null {
  const cleaned = raw
    .replace(/^(?:solve|calculate|find\s+x\s+(?:in|for)|equation)[:\s-]*/i, '')
    .trim();
  if (!cleaned.includes('=') || !/[xX]/.test(cleaned)) return null;
  const parts = cleaned.split('=');
  if (parts.length !== 2) return null;

  const left = parseQuadraticSide(parts[0]);
  const right = parseQuadraticSide(parts[1]);
  if (!left || !right) return null;

  const c = left[0] - right[0];
  const b = left[1] - right[1];
  const a = left[2] - right[2];

  if (Math.abs(a) < 1e-9) {
    if (Math.abs(b) < 1e-9) {
      return {
        category: 'linear_equation',
        shortAnswer: Math.abs(c) < 1e-9 ? 'Infinite solutions' : 'No solution',
        explanationEn:
          Math.abs(c) < 1e-9 ? 'Identity equation: infinite solutions.' : 'Contradiction: no solution.',
        explanationHi:
          Math.abs(c) < 1e-9 ? 'Is equation ke infinite solutions hain.' : 'Is equation ka koi solution nahi hai.',
      };
    }
    const x = -c / b;
    const ans = formatNum(x);
    return {
      category: 'linear_equation',
      shortAnswer: `x = ${ans}`,
      explanationEn: `Solving ${formatNum(b)}x + (${formatNum(c)}) = 0 gives x = ${ans}.`,
      explanationHi: `${formatNum(b)}x + (${formatNum(c)}) = 0 ko solve karne par x = ${ans} milta hai.`,
    };
  }

  const disc = b * b - 4 * a * c;
  if (disc > 1e-9) {
    const r1 = (-b + Math.sqrt(disc)) / (2 * a);
    const r2 = (-b - Math.sqrt(disc)) / (2 * a);
    const s1 = formatNum(r1);
    const s2 = formatNum(r2);
    return {
      category: 'quadratic_equation',
      shortAnswer: `x = ${s1}, ${s2}`,
      explanationEn: `Discriminant D = ${formatNum(disc)} > 0. Roots: x₁ = ${s1}, x₂ = ${s2}.`,
      explanationHi: `Quadratic formula se D = ${formatNum(disc)}. Do real roots mile: x = ${s1} aur x = ${s2}.`,
    };
  }
  if (Math.abs(disc) <= 1e-9) {
    const r = formatNum(-b / (2 * a));
    return {
      category: 'quadratic_equation',
      shortAnswer: `x = ${r} (repeated)`,
      explanationEn: `Discriminant D = 0. Repeated real root: x = ${r}.`,
      explanationHi: `Discriminant D = 0 hai, isliye ek repeated root mila: x = ${r}.`,
    };
  }
  const realPart = formatNum(-b / (2 * a));
  const imagPart = formatNum(Math.sqrt(-disc) / Math.abs(2 * a));
  return {
    category: 'quadratic_equation',
    shortAnswer: `x = ${realPart} ± ${imagPart}i`,
    explanationEn: `Discriminant D = ${formatNum(disc)} < 0. Complex roots: ${realPart} ± ${imagPart}i.`,
    explanationHi: `Discriminant D < 0 (${formatNum(disc)}) hai, isliye complex roots hain: ${realPart} ± ${imagPart}i.`,
  };
}

interface PolyTerm {
  coeff: number;
  power: number;
}

function parseGeneralPoly(expr: string): PolyTerm[] | null {
  let clean = expr.toLowerCase().replace(/²/g, '^2').replace(/³/g, '^3').replace(/\s+/g, '').replace(/\*/g, '');
  if (!clean || !/^[0-9x.+\-^]+$/.test(clean)) return null;
  if (clean[0] !== '+' && clean[0] !== '-') clean = `+${clean}`;
  const rawTerms = clean.match(/[+-][^+-]+/g);
  if (!rawTerms) return null;

  const terms: PolyTerm[] = [];
  for (const t of rawTerms) {
    if (t.includes('x^')) {
      const [cStr, pStr] = t.split('x^');
      const coeff = cStr === '+' || cStr === '' ? 1 : cStr === '-' ? -1 : Number(cStr);
      const power = Number(pStr);
      if (!Number.isFinite(coeff) || !Number.isFinite(power)) return null;
      terms.push({ coeff, power });
    } else if (t.includes('x')) {
      const cStr = t.replace('x', '');
      const coeff = cStr === '+' || cStr === '' ? 1 : cStr === '-' ? -1 : Number(cStr);
      if (!Number.isFinite(coeff)) return null;
      terms.push({ coeff, power: 1 });
    } else {
      const coeff = Number(t);
      if (!Number.isFinite(coeff)) return null;
      terms.push({ coeff, power: 0 });
    }
  }
  return terms;
}

function formatPoly(terms: PolyTerm[]): string {
  const nonZero = terms.filter((t) => Math.abs(t.coeff) > 1e-9);
  if (nonZero.length === 0) return '0';
  return nonZero
    .map((t, idx) => {
      const sign = t.coeff < 0 ? '-' : idx === 0 ? '' : '+';
      const absC = Math.abs(t.coeff);
      const cStr = t.power === 0 || Math.abs(absC - 1) > 1e-9 ? formatNum(absC) : '';
      const xPart = t.power === 0 ? '' : t.power === 1 ? 'x' : `x^${formatNum(t.power)}`;
      const body = `${cStr}${xPart}`;
      return idx === 0 ? `${sign}${body}` : ` ${sign} ${body}`;
    })
    .join('')
    .trim();
}

function trySolveCalculus(raw: string): SmartMathSolution | null {
  // Derivative: d/dx(x^3 + 2x) or derivative of x^3 + 2x
  const derivMatch = raw.match(
    /(?:d\s*\/\s*dx\s*\(?|derivative\s+of\s+)([0-9xX+\-^.*\s²³]+?)(?:\)|$)/i,
  );
  if (derivMatch) {
    const poly = parseGeneralPoly(derivMatch[1]);
    if (poly) {
      const dTerms = poly
        .filter((t) => t.power !== 0)
        .map((t) => ({ coeff: t.coeff * t.power, power: t.power - 1 }));
      const formatted = formatPoly(dTerms);
      return {
        category: 'derivative',
        shortAnswer: formatted,
        explanationEn: `d/dx(${derivMatch[1].trim()}) = ${formatted}.`,
        explanationHi: `${derivMatch[1].trim()} ka derivative ${formatted} hai.`,
      };
    }
  }

  // Definite integral: integral 0 to 2 of x^2  OR  integrate x^2 from 0 to 2
  const intMatchA = raw.match(
    /(?:integral|integrate)\s+(-?\d+(?:\.\d+)?)\s+to\s+(-?\d+(?:\.\d+)?)\s+(?:of\s+)?([0-9xX+\-^.*\s²³]+)/i,
  );
  const intMatchB = raw.match(
    /(?:integral|integrate)\s+(?:of\s+)?([0-9xX+\-^.*\s²³]+?)\s+from\s+(-?\d+(?:\.\d+)?)\s+to\s+(-?\d+(?:\.\d+)?)/i,
  );
  if (intMatchA || intMatchB) {
    const a = parseFloat((intMatchA ? intMatchA[1] : intMatchB![2]));
    const b = parseFloat((intMatchA ? intMatchA[2] : intMatchB![3]));
    const expr = (intMatchA ? intMatchA[3] : intMatchB![1]).trim();
    const poly = parseGeneralPoly(expr);
    if (poly && Number.isFinite(a) && Number.isFinite(b) && poly.every((t) => t.power !== -1)) {
      const anti = poly.map((t) => ({ coeff: t.coeff / (t.power + 1), power: t.power + 1 }));
      const evalAt = (x: number) => anti.reduce((sum, t) => sum + t.coeff * Math.pow(x, t.power), 0);
      const area = evalAt(b) - evalAt(a);
      const areaStr = formatNum(area);
      const antiStr = formatPoly(anti);
      return {
        category: 'integral',
        shortAnswer: areaStr,
        explanationEn: `Antiderivative is ${antiStr}. Definite integral from ${a} to ${b} = ${areaStr}.`,
        explanationHi: `Antiderivative ${antiStr} hai. Limit ${a} se ${b} tak definite integral = ${areaStr} hota hai.`,
      };
    }
  }

  return null;
}

export function solveSmartMath(rawInput: string): SmartMathSolution | null {
  const trimmed = rawInput.trim();
  if (!trimmed) return null;

  const pct = trySolvePercentage(trimmed);
  if (pct) return pct;

  const calc = trySolveCalculus(trimmed);
  if (calc) return calc;

  const eq = trySolveEquation(trimmed);
  if (eq) return eq;

  const cleanedExpr = trimmed
    .replace(/^(?:calculate|compute|solve|evaluate|what\s+is|kitna\s+hota\s+hai|kitna\s+hai)\s+/i, '')
    .replace(/[?=]+$/g, '')
    .trim();

  const frac = trySolveFraction(cleanedExpr);
  if (frac) return frac;

  const numeric = evaluateMathExpression(cleanedExpr);
  if (numeric !== null) {
    const isScientific = /(sin|cos|tan|sqrt|log|ln|abs|!|\^|pi|π)/i.test(cleanedExpr);
    const ans = formatNum(numeric);
    return {
      category: isScientific ? 'scientific' : 'arithmetic',
      shortAnswer: ans,
      explanationEn: `${cleanedExpr} = ${ans}.`,
      explanationHi: `${cleanedExpr} ka jawab ${ans} hai.`,
    };
  }

  return null;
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
  mm: { factor: 0.001, code: 'mm' },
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

const DATA_TO_MB: Record<string, { factor: number; code: string }> = {
  kb: { factor: 1 / 1024, code: 'KB' },
  mb: { factor: 1, code: 'MB' },
  gb: { factor: 1024, code: 'GB' },
  tb: { factor: 1024 * 1024, code: 'TB' },
};

const TIME_TO_SECONDS: Record<string, { factor: number; code: string }> = {
  sec: { factor: 1, code: 'sec' },
  second: { factor: 1, code: 'sec' },
  seconds: { factor: 1, code: 'sec' },
  min: { factor: 60, code: 'min' },
  minute: { factor: 60, code: 'min' },
  minutes: { factor: 60, code: 'min' },
  hr: { factor: 3600, code: 'hr' },
  hrs: { factor: 3600, code: 'hr' },
  hour: { factor: 3600, code: 'hr' },
  hours: { factor: 3600, code: 'hr' },
  day: { factor: 86400, code: 'days' },
  days: { factor: 86400, code: 'days' },
};

export function parseAndConvertText(input: string): UnitConversionResult | null {
  const match = input
    .toLowerCase()
    .match(/(\d+(?:\.\d+)?)\s*([a-z°]+)\s+(?:to|in|into|mein)\s+([a-z°]+)/i);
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

  for (const table of [LENGTH_TO_METERS, MASS_TO_KG, DATA_TO_MB, TIME_TO_SECONDS]) {
    const from = table[fromRaw];
    const to = table[toRaw];
    if (from && to) {
      const out = Math.round(((amount * from.factor) / to.factor) * 10000) / 10000;
      return {
        value: out,
        fromUnit: from.code,
        toUnit: to.code,
        formatted: `${amount} ${from.code} is ${out} ${to.code}`,
      };
    }
  }

  return null;
}
