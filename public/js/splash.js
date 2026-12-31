/**
 * Controls the animated splash/intro screen transition into the Home Screen.
 */
export function hideSplashScreen(minDurationMs = 1250) {
  const splash = document.getElementById('splashScreen');
  if (!splash) return;

  const elapsed = performance.now();
  const waitMs = Math.max(0, minDurationMs - elapsed);

  window.setTimeout(() => {
    splash.classList.add('splash-exit');
    window.setTimeout(() => {
      splash.remove();
    }, 450);
  }, waitMs);
}
