(() => {
  "use strict";
  if (window.__myoutubeGeckoContentInstalled) return;
  window.__myoutubeGeckoContentInstalled = true;
  try {
    if (window.DarkReader && typeof window.DarkReader.enable === "function") {
      window.DarkReader.enable({
        mode: 1, brightness: 100, contrast: 90, sepia: 0,
        darkSchemeBackgroundColor: "#000000", darkSchemeTextColor: "#ffffff",
        darkSchemeBorderColor: "#222222", darkSchemeScrollbarColor: "#333333",
        darkSchemeSelectionColor: "#264f78"
      });
    }
  } catch (_) {}
  const styleId = "myoutube-gecko-amoled";
  const css = [
    "html,body,ytm-app,ytm-browse,ytm-mobile-topbar-renderer,ytm-single-column-watch-next-results-renderer,#page-manager,#content,ytd-app,ytd-page-manager,ytd-browse,ytd-watch-flexy,ytd-two-column-browse-results-renderer{background-color:#000!important}",
    "ytm-app,ytd-app{--yt-spec-base-background:#000!important;--yt-spec-raised-background:#000!important;--yt-spec-menu-background:#080808!important;--yt-spec-general-background-a:#000!important;--yt-spec-general-background-b:#000!important;--yt-spec-general-background-c:#000!important}",
    ".video-ads,.ytp-ad-module,.ytp-ad-overlay-container,.ytp-ad-overlay-slot,.ytp-ad-player-overlay,.ytp-ad-image-overlay,.ytp-ad-text-overlay,.ytp-ad-skip-button-container,#player-ads,ytd-display-ad-renderer,ytd-promoted-sparkles-web-renderer,ytd-ad-slot-renderer,ytd-in-feed-ad-layout-renderer,ytd-banner-promo-renderer,ytd-mealbar-promo-renderer,ytd-statement-banner-renderer,ytm-promoted-sparkles-web-renderer,ytm-companion-slot,ytm-ad,ytm-promoted-video-renderer,ytm-promoted-sparkles-text-search-renderer{display:none!important;visibility:hidden!important;max-height:0!important}",
    "body,body *:not(yt-icon):not(yt-icon *):not(.material-icons):not([class*='icon']):not(svg):not(svg *){font-family:system-ui,-apple-system,BlinkMacSystemFont,Roboto,sans-serif!important}"
  ].join("");
  function installStyle() {
    if (!document.documentElement) return;
    let style = document.getElementById(styleId);
    if (!style) {
      style = document.createElement("style");
      style.id = styleId;
      (document.head || document.documentElement).appendChild(style);
    }
    if (style.textContent !== css) style.textContent = css;
  }
  installStyle();
  new MutationObserver(() => {
    if (!document.getElementById(styleId)) installStyle();
  }).observe(document.documentElement, { childList: true, subtree: true });
  try {
    Object.defineProperties(document, {
      hidden: { configurable: true, get: () => false },
      visibilityState: { configurable: true, get: () => "visible" }
    });
  } catch (_) {}
  const suppressVisibility = event => {
    event.stopImmediatePropagation();
    event.stopPropagation();
  };
  document.addEventListener("visibilitychange", suppressVisibility, true);
  window.addEventListener("visibilitychange", suppressVisibility, true);
  document.addEventListener("freeze", suppressVisibility, true);
  window.addEventListener("freeze", suppressVisibility, true);
  function sendAltPulse() {
    for (const type of ["keydown", "keyup"]) {
      document.dispatchEvent(new KeyboardEvent(type, {
        bubbles: true, cancelable: true, key: "Alt", code: "AltLeft",
        keyCode: 18, which: 18
      }));
    }
  }
  function schedulePulse() {
    const jitter = Math.floor(Math.random() * 10000) - 5000;
    window.setTimeout(() => { sendAltPulse(); schedulePulse(); }, Math.max(60000 + jitter, 1000));
  }
  schedulePulse();
})();
