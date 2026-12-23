(function () {
  'use strict';

  if (window.__myoutubeMorpheInspiredAdFilter) return;
  window.__myoutubeMorpheInspiredAdFilter = true;

  // WebView adaptation of Morphe's ad categories. These are independently
  // authored DOM selectors, not copied Morphe patch or extension code.
  var STYLE_ID = 'myoutube-morphe-inspired-ad-filter';
  var AD_SELECTORS = [
    // General / promoted feed placements.
    'ytd-display-ad-renderer',
    'ytd-promoted-sparkles-web-renderer',
    'ytd-promoted-video-renderer',
    'ytd-ad-slot-renderer',
    'ytd-in-feed-ad-layout-renderer',
    'ytd-companion-slot-renderer',
    'ytd-action-companion-ad-renderer',
    'ytd-banner-promo-renderer',
    'ytd-mealbar-promo-renderer',
    'ytm-promoted-sparkles-web-renderer',
    'ytm-promoted-video-renderer',
    'ytm-ad',
    'ytm-companion-ad-renderer',
    'ytm-companion-slot',
    // Explicit player overlay placements; do not hide the player or video surface.
    '.ytp-ad-overlay-container',
    '.ytp-ad-overlay-slot',
    '.ytp-ad-image-overlay',
    '.ytp-ad-text-overlay',
    '.ytp-ad-player-overlay-instream-info'
  ];

  var CSS = AD_SELECTORS.join(',') +
    '{display:none!important;visibility:hidden!important;max-height:0!important;min-height:0!important}' +
    '.html5-video-player.ad-showing .ytp-ad-overlay-container,' +
    '.html5-video-player.ad-interrupting .ytp-ad-overlay-container{' +
    'display:none!important;visibility:hidden!important}';

  function installStyle() {
    var root = document.head || document.documentElement;
    if (!root) return;
    var style = document.getElementById(STYLE_ID);
    if (!style) {
      style = document.createElement('style');
      style.id = STYLE_ID;
      root.appendChild(style);
    }
    if (style.textContent !== CSS) style.textContent = CSS;
  }

  // Only press a control whose class explicitly identifies it as YouTube's
  // ad-skip button, and only while the player reports an active ad.
  function skipExplicitAdButton() {
    var players = document.querySelectorAll('.html5-video-player.ad-showing, .html5-video-player.ad-interrupting');
    for (var i = 0; i < players.length; i++) {
      var player = players[i];
      var button = player.querySelector(
        '.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button'
      );
      if (!button || button.disabled) continue;
      var rect = button.getBoundingClientRect();
      var style = window.getComputedStyle(button);
      if (rect.width > 0 && rect.height > 0 &&
          style.display !== 'none' && style.visibility !== 'hidden' &&
          style.pointerEvents !== 'none') {
        button.click();
      }
    }
  }

  function refresh() {
    installStyle();
    skipExplicitAdButton();
  }

  installStyle();
  skipExplicitAdButton();

  // YouTube is a single-page application. Observe inserted ad cards and player
  // controls, but avoid polling, changing media volume, or seeking video time.
  if (document.documentElement && !window.__myoutubeMorpheAdObserver) {
    var scheduled = false;
    window.__myoutubeMorpheAdObserver = new MutationObserver(function () {
      if (scheduled) return;
      scheduled = true;
      window.requestAnimationFrame(function () {
        scheduled = false;
        refresh();
      });
    });
    window.__myoutubeMorpheAdObserver.observe(document.documentElement, {
      childList: true,
      subtree: true
    });
  }

  window.addEventListener('yt-navigate-finish', refresh, true);
  window.addEventListener('yt-page-data-updated', refresh, true);
})();
