// Safe offline recursive-descent arithmetic evaluator & unit converter (zero eval)

interface Token {
  type: 'num' | 'op' | 'lparen' | 'rparen' | 'fn';
  value: string;
}

function tokenizeMath(expr: string): Token[] {
  const tokens: Token[] = [];
  let i = 0;
  const s = expr.replace(/\s+/g, '').replace(/×/g, '*').replace(/÷/g, '/');

  while (i < s.length) {
    const ch = s[i];
    if (/[0-9.]/.test(ch)) {
      let num = '';
      while (i < s.length && /[0-9.]/.test(s[i])) {
        num += s[i];
        i++;
      }
      if ((num.match(/\./g) || []).length > 1) {
        throw new Error('Invalid number');
      }
      tokens.push({ type: 'num', value: num });
      continue;
    }
    if (ch === '(') {
      tokens.push({ type: 'lparen', value: ch });
      i++;
      continue;
    }
    if (ch === ')') {
      tokens.push({ type: 'rparen', value: ch });
      i++;
      continue;
    }
    if ('+-*/%^'.includes(ch)) {
      tokens.push({ type: 'op', value: ch });
      i++;
      continue;
    }
    if (s.slice(i, i + 4).toLowerCase() === 'sqrt') {
      tokens.push({ type: 'fn', value: 'sqrt' });
      i += 4;
      continue;
    }
    throw new Error(`Unsupported character: ${ch}`);
  }
  return tokens;
}

export function evaluateMathExpression(raw: string): number | null {
  try {
    const normalized = raw
      .toLowerCase()
      .replace(/plus/g, '+')
      .replace(/minus/g, '-')
      .replace(/times|multiplied by|into|guna/g, '*')
      .replace(/divided by|divide by|bhag/g, '/')
      .replace(/mod|modulo/g, '%')
      .replace(/[^0-9+\-*/%^().sqrt\s]/g, ' ')
      .trim();

    if (!normalized || !/[0-9]/.test(normalized)) return null;
    const tokens = tokenizeMath(normalized);
    if (tokens.length === 0) return null;

    let pos = 0;
    const peek = (): Token | undefined => tokens[pos];
    const consume = (): Token => tokens[pos++];

    function parseExpression(): number {
      let left = parseTerm();
      while (peek()?.type === 'op' && (peek()?.value === '+' || peek()?.value === '-')) {
        const op = consume().value;
        const right = parseTerm();
        left = op === '+' ? left + right : left - right;
      }
      return left;
    }

    function parseTerm(): number {
      let left = parsePower();
      while (
        peek()?.type === 'op' &&
        (peek()?.value === '*' || peek()?.value === '/' || peek()?.value === '%')
      ) {
        const op = consume().value;
        const right = parsePower();
        if (op === '*') left *= right;
        else if (op === '/') {
          if (right === 0) throw new Error('Division by zero');
          left /= right;
        } else {
          if (right === 0) throw new Error('Modulo by zero');
          left %= right;
        }
      }
      return left;
    }

    function parsePower(): number {
      const base = parseUnary();
      if (peek()?.type === 'op' && peek()?.value === '^') {
        consume();
        const exp = parsePower();
        return Math.pow(base, exp);
      }
      return base;
    }

    function parseUnary(): number {
      if (peek()?.type === 'op' && (peek()?.value === '+' || peek()?.value === '-')) {
        const op = consume().value;
        const val = parseUnary();
        return op === '-' ? -val : val;
      }
      if (peek()?.type === 'fn' && peek()?.value === 'sqrt') {
        consume();
        const val = parsePrimary();
        if (val < 0) throw new Error('Negative sqrt');
        return Math.sqrt(val);
      }
      return parsePrimary();
    }

    function parsePrimary(): number {
      const tok = peek();
      if (!tok) throw new Error('Unexpected end');
      if (tok.type === 'num') {
        consume();
        return parseFloat(tok.value);
      }
      if (tok.type === 'lparen') {
        consume();
        const inner = parseExpression();
        if (peek()?.type !== 'rparen') throw new Error('Missing )');
        consume();
        return inner;
      }
      throw new Error('Unexpected token');
    }

    const result = parseExpression();
    if (pos !== tokens.length || !Number.isFinite(result)) return null;
    return Math.round(result * 1000000) / 1000000;
  } catch {
    return null;
  }
}

export interface UnitConversionResult {
  value: number;
  fromUnit: string;
  toUnit: string;
  result: number;
  formatted: string;
}

const UNIT_ALIASES: Record<string, string> = {
  km: 'km',
  kilometer: 'km',
  kilometers: 'km',
  kilometre: 'km',
  kilometres: 'km',
  m: 'm',
  meter: 'm',
  meters: 'm',
  metre: 'm',
  metres: 'm',
  cm: 'cm',
  centimeter: 'cm',
  centimeters: 'cm',
  mm: 'mm',
  millimeter: 'mm',
  millimeters: 'mm',
  mi: 'mi',
  mile: 'mi',
  miles: 'mi',
  ft: 'ft',
  foot: 'ft',
  feet: 'ft',
  in: 'in',
  inch: 'in',
  inches: 'in',
  yd: 'yd',
  yard: 'yd',
  yards: 'yd',
  kg: 'kg',
  kilogram: 'kg',
  kilograms: 'kg',
  g: 'g',
  gram: 'g',
  grams: 'g',
  mg: 'mg',
  lb: 'lb',
  lbs: 'lb',
  pound: 'lb',
  pounds: 'lb',
  oz: 'oz',
  ounce: 'oz',
  ounces: 'oz',
  c: 'c',
  celsius: 'c',
  centigrade: 'c',
  f: 'f',
  fahrenheit: 'f',
  k: 'k',
  kelvin: 'k',
  mb: 'mb',
  gb: 'gb',
  tb: 'tb',
  kb: 'kb',
  b: 'b',
  byte: 'b',
  bytes: 'b',
  sec: 's',
  secs: 's',
  second: 's',
  seconds: 's',
  s: 's',
  min: 'min',
  mins: 'min',
  minute: 'min',
  minutes: 'min',
  hr: 'hr',
  hrs: 'hr',
  hour: 'hr',
  hours: 'hr',
  day: 'day',
  days: 'day',
  kmh: 'kmh',
  kph: 'kmh',
  mph: 'mph',
  ms: 'ms',
};

const LINEAR_CATEGORIES: Record<string, Record<string, number>> = {
  length: {
    m: 1,
    km: 1000,
    cm: 0.01,
    mm: 0.001,
    mi: 1609.344,
    yd: 0.9144,
    ft: 0.3048,
    in: 0.0254,
  },
  mass: {
    kg: 1,
    g: 0.001,
    mg: 0.000001,
    lb: 0.45359237,
    oz: 0.0283495231,
  },
  data: {
    b: 1,
    kb: 1024,
    mb: 1024 * 1024,
    gb: 1024 * 1024 * 1024,
    tb: 1024 * 1024 * 1024 * 1024,
  },
  time: {
    s: 1,
    min: 60,
    hr: 3600,
    day: 86400,
  },
  speed: {
    ms: 1,
    kmh: 1 / 3.6,
    mph: 0.44704,
  },
};

export function convertUnits(
  amount: number,
  rawFrom: string,
  rawTo: string,
): UnitConversionResult | null {
  const fromUnit = UNIT_ALIASES[rawFrom.toLowerCase()];
  const toUnit = UNIT_ALIASES[rawTo.toLowerCase()];
  if (!fromUnit || !toUnit || !Number.isFinite(amount)) return null;

  // Temperature
  if (['c', 'f', 'k'].includes(fromUnit) && ['c', 'f', 'k'].includes(toUnit)) {
    let celsius = amount;
    if (fromUnit === 'f') celsius = ((amount - 32) * 5) / 9;
    else if (fromUnit === 'k') celsius = amount - 273.15;

    let out = celsius;
    if (toUnit === 'f') out = (celsius * 9) / 5 + 32;
    else if (toUnit === 'k') out = celsius + 273.15;

    const rounded = Math.round(out * 10000) / 10000;
    return {
      value: amount,
      fromUnit,
      toUnit,
      result: rounded,
      formatted: `${amount} °${fromUnit.toUpperCase()} = ${rounded} °${toUnit.toUpperCase()}`,
    };
  }

  for (const factors of Object.values(LINEAR_CATEGORIES)) {
    if (fromUnit in factors && toUnit in factors) {
      const base = amount * factors[fromUnit];
      const out = base / factors[toUnit];
      const rounded = Math.round(out * 10000) / 10000;
      return {
        value: amount,
        fromUnit,
        toUnit,
        result: rounded,
        formatted: `${amount} ${fromUnit} = ${rounded} ${toUnit}`,
      };
    }
  }

  return null;
}

export function parseAndConvertText(text: string): UnitConversionResult | null {
  const match = text
    .toLowerCase()
    .match(/(-?\d+(?:\.\d+)?)\s*([a-zA-Z]+)\s+(?:to|in|into|me|mein)\s+([a-zA-Z]+)/);
  if (!match) return null;
  const val = parseFloat(match[1]);
  return convertUnits(val, match[2], match[3]);
}
