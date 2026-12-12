import test from 'node:test';
import assert from 'node:assert/strict';
import { executeBrowserNavigation } from './browserNav';

test('attempts anchor nav on voice callback when DOM exists, shows fallback, and never falsely claims Opened YouTube', () => {
  let clicked = false;
  const res = executeBrowserNavigation('https://www.youtube.com', 'YouTube', {
    userInitiated: false,
    hasUserActivation: false,
    inEmbeddedPreview: true,
    triggerAnchorClick: () => {
      clicked = true;
      return true;
    },
  });

  assert.equal(clicked, true);
  assert.equal(res.initiated, true);
  assert.equal(res.requiresFallbackClick, true);
  assert.doesNotMatch(res.statusMessage, /\bOpened YouTube\b/);
  assert.doesNotMatch(res.badgeText, /\bOpened YouTube\b/);
});

test('uses real anchor navigation on user submit and exposes fallback in embedded Preview', () => {
  let navigatedUrl = '';
  const res = executeBrowserNavigation('https://www.youtube.com', 'YouTube', {
    userInitiated: true,
    hasUserActivation: true,
    inEmbeddedPreview: true,
    triggerAnchorClick: (url) => {
      navigatedUrl = url;
      return true;
    },
  });

  assert.equal(navigatedUrl, 'https://www.youtube.com');
  assert.equal(res.initiated, true);
  assert.equal(res.requiresFallbackClick, true);
  assert.doesNotMatch(res.statusMessage, /^Opened YouTube/);
  assert.match(res.statusMessage, /Open YouTube/);
});

test('reports Opened YouTube only when user-initiated top-level anchor navigation succeeds', () => {
  let navigatedUrl = '';
  const res = executeBrowserNavigation('https://www.youtube.com', 'YouTube', {
    userInitiated: true,
    hasUserActivation: true,
    inEmbeddedPreview: false,
    triggerAnchorClick: (url) => {
      navigatedUrl = url;
      return true;
    },
  });

  assert.equal(navigatedUrl, 'https://www.youtube.com');
  assert.equal(res.initiated, true);
  assert.equal(res.requiresFallbackClick, false);
  assert.match(res.statusMessage, /Opened YouTube/);
  assert.equal(res.badgeText, 'Opened YouTube');
});
