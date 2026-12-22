(function () {
  "use strict";
  if (window.__myoutubeCommunityTools) return;
  window.__myoutubeCommunityTools = true;

  var API = "https://sponsor.ajay.app";
  var THUMB_API = "https://dearrow-thumb.ajay.app/api/v1/getThumbnail";
  var CATEGORIES = [
    "sponsor", "selfpromo", "interaction", "intro", "outro",
    "preview", "hook", "music_offtopic", "filler", "exclusive_access"
  ];
  var segmentCache = Object.create(null);
  var brandingCache = Object.create(null);
  var brandingPending = Object.create(null);
  var activeVideoId = "";
  var activeSegments = [];
  var videoBindings = new WeakSet();
  var brandingTimer = 0;
  var lastSkipKey = "";

  function videoIdFromUrl(value) {
    try {
      var url = new URL(value, location.href);
      var id = url.searchParams.get("v");
      if (id) return id;
      var match = url.pathname.match(/^\/(?:shorts|embed|live)\/([A-Za-z0-9_-]{6,})/);
      if (match) return match[1];
      if (url.hostname === "youtu.be") return url.pathname.slice(1).split("/")[0];
    } catch (_) {}
    return "";
  }

  function currentVideoId() {
    return videoIdFromUrl(location.href);
  }

  async function hashPrefix(id) {
    if (!window.crypto || !crypto.subtle || !window.TextEncoder) return null;
    var digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(id));
    return Array.from(new Uint8Array(digest), function (b) {
      return b.toString(16).padStart(2, "0");
    }).join("").slice(0, 4);
  }

  async function getSegments(id) {
    if (Object.prototype.hasOwnProperty.call(segmentCache, id)) return segmentCache[id];
    try {
      var prefix = await hashPrefix(id);
      if (!prefix) return [];
      var params = new URLSearchParams({
        categories: JSON.stringify(CATEGORIES),
        actionTypes: JSON.stringify(["skip"]),
        service: "YouTube"
      });
      var response = await fetch(API + "/api/skipSegments/" + prefix + "?" + params.toString(), {
        method: "GET",
        headers: { "Accept": "application/json" },
        credentials: "omit",
        cache: "force-cache"
      });
      if (!response.ok) {
        segmentCache[id] = [];
        return [];
      }
      var candidates = await response.json();
      var match = Array.isArray(candidates) ? candidates.find(function (item) {
        return item && item.videoID === id;
      }) : null;
      var list = match && Array.isArray(match.segments) ? match.segments : [];
      segmentCache[id] = list.filter(function (item) {
        return item && Array.isArray(item.segment) &&
          Number.isFinite(Number(item.segment[0])) &&
          Number.isFinite(Number(item.segment[1])) &&
          Number(item.segment[1]) > Number(item.segment[0]);
      }).sort(function (a, b) {
        return Number(a.segment[0]) - Number(b.segment[0]);
      });
      return segmentCache[id];
    } catch (_) {
      return [];
    }
  }

  function categoryLabel(category) {
    return String(category || "segment").replace(/_/g, " ");
  }

  function skipAt(video) {
    if (!video || video.paused || video.seeking || !activeSegments.length) return;
    var now = video.currentTime;
    for (var i = 0; i < activeSegments.length; i++) {
      var item = activeSegments[i];
      var start = Number(item.segment[0]);
      var end = Number(item.segment[1]);
      if (now >= start - 0.12 && now < end - 0.18) {
        var key = activeVideoId + ":" + (item.UUID || start + "-" + end);
        if (lastSkipKey === key) return;
        lastSkipKey = key;
        try {
          video.currentTime = Math.min(end + 0.08, Number.isFinite(video.duration) ? video.duration : end + 0.08);
        } catch (_) {}
        return;
      }
    }
  }

  async function activateVideo(id) {
    if (!id || id === activeVideoId) return;
    activeVideoId = id;
    activeSegments = [];
    lastSkipKey = "";
    var segments = await getSegments(id);
    if (activeVideoId === id) activeSegments = segments;
  }

  async function getBranding(id) {
    if (!id) return null;
    if (Object.prototype.hasOwnProperty.call(brandingCache, id)) return brandingCache[id];
    if (brandingPending[id]) return brandingPending[id];
    brandingPending[id] = (async function () {
      try {
        var prefix = await hashPrefix(id);
        if (!prefix) return null;
        var response = await fetch(API + "/api/branding/" + prefix + "?service=YouTube", {
          headers: { "Accept": "application/json" },
          credentials: "omit",
          cache: "force-cache"
        });
        if (!response.ok) return null;
        var data = await response.json();
        var entry = data && data[id] ? data[id] : null;
        brandingCache[id] = entry;
        return entry;
      } catch (_) {
        return null;
      } finally {
        delete brandingPending[id];
      }
    })();
    return brandingPending[id];
  }

  function trustedChoice(items) {
    if (!Array.isArray(items)) return null;
    return items.find(function (item) {
      return item && item.original !== true && (item.locked === true || Number(item.votes) >= 0);
    }) || null;
  }

  function applyCurrentTitle(id, branding) {
    var choice = trustedChoice(branding && branding.titles);
    if (!choice || !choice.title) return;
    var selectors = [
      "ytm-slim-video-metadata-section-renderer h1",
      "ytm-video-primary-info-renderer h1",
      "ytm-watch-metadata h1",
      "h1.title"
    ];
    var nodes = document.querySelectorAll(selectors.join(","));
    for (var i = 0; i < nodes.length; i++) {
      var node = nodes[i];
      if (!node || !node.textContent || node.closest("a")) continue;
      if (!node.dataset.myoutubeDeArrowTitle) {
        node.dataset.myoutubeDeArrowTitle = "1";
        node.dataset.myoutubeOriginalTitle = node.textContent;
      }
      if (node.textContent.trim() !== choice.title) node.textContent = choice.title;
    }
    if (document.title && !document.title.startsWith(choice.title)) {
      document.title = choice.title + " - YouTube";
    }
  }

  function videoIdFromAnchor(anchor) {
    if (!anchor) return "";
    return videoIdFromUrl(anchor.href || anchor.getAttribute("href") || "");
  }

  async function applyFeedTitle(anchor, id) {
    var branding = await getBranding(id);
    if (!anchor || !anchor.isConnected) return;
    var choice = trustedChoice(branding && branding.titles);
    if (!choice || !choice.title) return;
    var card = anchor.closest(
      "ytm-video-with-context-renderer,ytm-compact-video-renderer,ytm-rich-item-renderer," +
      "ytd-rich-item-renderer,ytd-video-renderer,ytm-reel-item-renderer"
    ) || anchor.parentElement;
    if (!card) return;
    var titleNode = card.querySelector(
      ".media-item-headline,.compact-media-item-headline,#video-title,h3"
    );
    if (!titleNode || titleNode.closest("a") && titleNode.closest("a") !== anchor) return;
    if (!titleNode.dataset.myoutubeDeArrowTitle) {
      titleNode.dataset.myoutubeDeArrowTitle = "1";
      titleNode.dataset.myoutubeOriginalTitle = titleNode.textContent || "";
    }
    if (titleNode.textContent.trim() !== choice.title) titleNode.textContent = choice.title;
  }

  async function applyFeedThumbnail(anchor, img, id) {
    if (!anchor || !img || !id || !img.isConnected) return;
    var rect = img.getBoundingClientRect();
    if (rect.bottom < -window.innerHeight || rect.top > window.innerHeight * 2) return;
    var branding = await getBranding(id);
    if (!img.isConnected) return;
    var choice = trustedChoice(branding && branding.thumbnails);
    if (!choice || !Number.isFinite(Number(choice.timestamp))) return;
    var signature = id + ":" + choice.timestamp;
    if (img.dataset.myoutubeDeArrowThumb === signature) return;
    if (!img.dataset.myoutubeOriginalSrc) img.dataset.myoutubeOriginalSrc = img.currentSrc || img.src;
    img.dataset.myoutubeDeArrowThumb = signature;
    img.removeAttribute("srcset");
    img.src = THUMB_API + "?videoID=" + encodeURIComponent(id) + "&time=" + encodeURIComponent(choice.timestamp);
    img.onerror = function () {
      if (img.dataset.myoutubeDeArrowThumb === signature) {
        img.dataset.myoutubeDeArrowThumb = "failed:" + signature;
        if (img.dataset.myoutubeOriginalSrc) img.src = img.dataset.myoutubeOriginalSrc;
      }
    };
  }

  async function refreshDeArrow() {
    var id = currentVideoId();
    if (id) {
      var currentBranding = await getBranding(id);
      if (currentVideoId() === id) applyCurrentTitle(id, currentBranding);
    }
    var anchors = document.querySelectorAll(
      'a[href*="watch?v="],a[href^="/shorts/"],a[href*="youtu.be/"]'
    );
    var count = 0;
    for (var i = 0; i < anchors.length && count < 12; i++) {
      var anchor = anchors[i];
      var cardId = videoIdFromAnchor(anchor);
      if (!cardId) continue;
      var img = anchor.querySelector("img");
      if (!img) continue;
      count++;
      applyFeedTitle(anchor, cardId);
      applyFeedThumbnail(anchor, img, cardId);
    }
  }

  function scheduleDeArrow() {
    if (brandingTimer) clearTimeout(brandingTimer);
    brandingTimer = setTimeout(function () {
      brandingTimer = 0;
      refreshDeArrow();
    }, 900);
  }

  function tick() {
    var id = currentVideoId();
    if (id && id !== activeVideoId) activateVideo(id);
    var videos = document.querySelectorAll("video");
    for (var i = 0; i < videos.length; i++) {
      var video = videos[i];
      if (!videoBindings.has(video)) {
        videoBindings.add(video);
        video.addEventListener("timeupdate", function (event) {
          skipAt(event.currentTarget);
        }, { passive: true });
        video.addEventListener("play", function (event) {
          skipAt(event.currentTarget);
        }, { passive: true });
      }
      if (video === document.querySelector("video")) skipAt(video);
    }
  }

  function start() {
    tick();
    scheduleDeArrow();
    window.addEventListener("yt-navigate-finish", function () {
      activeVideoId = "";
      activeSegments = [];
      lastSkipKey = "";
      tick();
      scheduleDeArrow();
    }, true);
    window.addEventListener("popstate", function () {
      activeVideoId = "";
      activeSegments = [];
      lastSkipKey = "";
      tick();
      scheduleDeArrow();
    }, true);
    if (document.documentElement) {
      new MutationObserver(scheduleDeArrow).observe(document.documentElement, {
        childList: true,
        subtree: true
      });
    }
    window.setInterval(tick, 500);
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", start, { once: true });
  } else {
    start();
  }
})();