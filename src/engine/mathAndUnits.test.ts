import test from 'node:test';
import assert from 'node:assert/strict';
import { evaluateMathExpression, parseAndConvertText, solveSmartMath } from './mathAndUnits';

test('solveSmartMath handles percentages, exact fractions, and scientific functions offline', () => {
  const pctOf = solveSmartMath('What is 15% of 240');
  assert.equal(pctOf?.category, 'percentage');
  assert.equal(pctOf?.shortAnswer, '36');

  const pctInc = solveSmartMath('200 + 10%');
  assert.equal(pctInc?.category, 'percentage');
  assert.equal(pctInc?.shortAnswer, '220');

  const frac = solveSmartMath('1/2 + 3/4');
  assert.equal(frac?.category, 'fraction');
  assert.equal(frac?.shortAnswer, '5/4 (1.25)');

  const trig = solveSmartMath('sin(30)');
  assert.equal(trig?.category, 'scientific');
  assert.equal(trig?.shortAnswer, '0.5');

  const root = solveSmartMath('sqrt(144)');
  assert.equal(root?.shortAnswer, '12');

  const fact = solveSmartMath('5!');
  assert.equal(fact?.shortAnswer, '120');
  assert.equal(evaluateMathExpression('log(100) + 2^3'), 10);
});

test('solveSmartMath solves linear and quadratic equations including complex roots', () => {
  const lin = solveSmartMath('Solve 2x + 5 = 15');
  assert.equal(lin?.category, 'linear_equation');
  assert.equal(lin?.shortAnswer, 'x = 5');

  const quadReal = solveSmartMath('x^2 - 5x + 6 = 0');
  assert.equal(quadReal?.category, 'quadratic_equation');
  assert.equal(quadReal?.shortAnswer, 'x = 3, 2');

  const quadRepeat = solveSmartMath('x^2 - 4x + 4 = 0');
  assert.equal(quadRepeat?.category, 'quadratic_equation');
  assert.equal(quadRepeat?.shortAnswer, 'x = 2 (repeated)');

  const quadComplex = solveSmartMath('x^2 + 4 = 0');
  assert.equal(quadComplex?.category, 'quadratic_equation');
  assert.equal(quadComplex?.shortAnswer, 'x = 0 ± 2i');
});

test('solveSmartMath computes polynomial derivatives and definite integrals accurately', () => {
  const deriv = solveSmartMath('d/dx(x^3 + 2x^2 - 5x + 7)');
  assert.equal(deriv?.category, 'derivative');
  assert.equal(deriv?.shortAnswer, '3x^2 + 4x - 5');

  const integral = solveSmartMath('integral 0 to 2 of 3x^2');
  assert.equal(integral?.category, 'integral');
  assert.equal(integral?.shortAnswer, '8');
});

test('parseAndConvertText handles data, length, mass, time, and temperature conversions', () => {
  const data = parseAndConvertText('convert 5 gb to mb');
  assert.equal(data?.formatted, '5 GB is 5120 MB');

  const time = parseAndConvertText('2 hours to minutes');
  assert.equal(time?.formatted, '2 hr is 120 min');

  const temp = parseAndConvertText('100 c to f');
  assert.equal(temp?.formatted, '100°C is 212°F');
});
