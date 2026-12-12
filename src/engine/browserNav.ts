export interface BrowserNavEnvironment {
  userInitiated: boolean;
  hasUserActivation: boolean;
  inEmbeddedPreview: boolean;
  triggerAnchorClick?: (url: string) => boolean;
}

export interface BrowserNavResult {
  url: string;
  label: string;
  initiated: boolean;
  inEmbeddedPreview: boolean;
  requiresFallbackClick: boolean;
  statusMessage: string;
  badgeText: string;
}

export function performAnchorNavigation(url: string): boolean {
  if (typeof document === 'undefined') return false;
  try {
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.target = '_blank';
    anchor.rel = 'noopener noreferrer';
    anchor.style.display = 'none';
    document.body.appendChild(anchor);
    anchor.click();
    document.body.removeChild(anchor);
    return true;
  } catch {
    return false;
  }
}

export function detectBrowserNavEnvironment(userInitiated: boolean): BrowserNavEnvironment {
  const hasDoc = typeof document !== 'undefined';
  const hasWin = typeof window !== 'undefined';
  let inEmbeddedPreview = false;
  if (hasWin) {
    try {
      inEmbeddedPreview = window.self !== window.top;
    } catch {
      inEmbeddedPreview = true;
    }
  }
  const navActivation =
    typeof navigator !== 'undefined'
      ? (navigator as unknown as { userActivation?: { isActive?: boolean } }).userActivation
      : undefined;
  const hasUserActivation =
    userInitiated && (navActivation ? Boolean(navActivation.isActive) : hasDoc);

  return {
    userInitiated,
    hasUserActivation,
    inEmbeddedPreview,
    triggerAnchorClick: hasDoc ? performAnchorNavigation : undefined,
  };
}

export function executeBrowserNavigation(
  url: string,
  label: string,
  env: BrowserNavEnvironment,
): BrowserNavResult {
  const canAttempt = Boolean(env.triggerAnchorClick);
  const attempted = canAttempt ? Boolean(env.triggerAnchorClick?.(url)) : false;
  const trustedDirectNavigation = attempted && env.userInitiated && env.hasUserActivation && !env.inEmbeddedPreview;

  if (!attempted || !env.userInitiated || !env.hasUserActivation) {
    return {
      url,
      label,
      initiated: attempted,
      inEmbeddedPreview: env.inEmbeddedPreview,
      requiresFallbackClick: true,
      statusMessage: attempted
        ? `Triggered ${label} (${url}). If Chrome blocked auto-open, tap "Open ${label}" below.`
        : `Command recognized for ${label}. Tap "Open ${label}" below to open it in Chrome.`,
      badgeText: `Tap Open ${label} below`,
    };
  }

  if (env.inEmbeddedPreview) {
    return {
      url,
      label,
      initiated: true,
      inEmbeddedPreview: true,
      requiresFallbackClick: true,
      statusMessage: `Navigation requested for ${label}. If embedded Preview blocked the new tab, tap "Open ${label}" below.`,
      badgeText: `Preview fallback ready · Open ${label}`,
    };
  }

  return {
    url,
    label,
    initiated: trustedDirectNavigation,
    inEmbeddedPreview: false,
    requiresFallbackClick: false,
    statusMessage: `Opened ${label} (${url}), Sir.`,
    badgeText: `Opened ${label}`,
  };
}
