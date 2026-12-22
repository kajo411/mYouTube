(() => {
  "use strict";
  const protectedDomains = [
    "youtube.com", "youtube-nocookie.com", "googlevideo.com", "ytimg.com",
    "ggpht.com", "youtubei.googleapis.com", "youtube.googleapis.com",
    "accounts.google.com", "gstatic.com", "googleusercontent.com"
  ];
  const blockedDomains = new Set([
    "doubleclick.net", "googlesyndication.com", "googleadservices.com",
    "adservice.google.com", "adnxs.com", "adsrvr.org", "adform.net",
    "advertising.com", "amazon-adsystem.com", "criteo.com", "criteo.net",
    "taboola.com", "outbrain.com", "moatads.com", "pubmatic.com",
    "rubiconproject.com", "openx.net", "casalemedia.com", "smartadserver.com",
    "serving-sys.com", "zedo.com", "adsafeprotected.com", "sharethrough.com",
    "bidswitch.net", "lijit.com", "33across.com", "undertone.com",
    "yieldmo.com", "a-mo.net", "sonobi.com", "imrworldwide.com",
    "scorecardresearch.com", "quantserve.com", "bluekai.com", "krxd.net",
    "demdex.net", "rlcdn.com", "tapad.com", "agkn.com", "gumgum.com",
    "adroll.com", "adsymptotic.com", "ad.gt", "adcolony.com", "applovin.com",
    "unity3d.com", "inmobi.com", "inmobi.net", "vungle.com", "liftoff.io",
    "chartboost.com", "ironsrc.com", "supersonic.com", "fyber.com",
    "smaato.net", "loopme.com", "teads.tv", "exelator.com", "ads-twitter.com",
    "ads.linkedin.com", "analytics.yahoo.com", "ads.yahoo.com",
    "adserver.yahoo.com", "pixel.facebook.com", "an.facebook.com",
    "connect.facebook.net"
  ]);
  const blockedPaths = [
    "/pagead/ads", "/pagead/lvz", "/api/stats/ads", "/get_midroll_info",
    "/ptracking", "/pagead/gen_204"
  ];
  const matchesDomain = (host, domain) => host === domain || host.endsWith("." + domain);
  const isProtected = host => protectedDomains.some(domain => matchesDomain(host, domain));
  function isBlocked(host) {
    let candidate = host;
    while (candidate) {
      if (blockedDomains.has(candidate)) return true;
      const dot = candidate.indexOf(".");
      if (dot < 0) break;
      candidate = candidate.slice(dot + 1);
    }
    return false;
  }
  fetch(browser.runtime.getURL("hagezi-pro-domains.txt"))
    .then(response => response.ok ? response.text() : "")
    .then(text => {
      for (const raw of text.split(/\r?\n/)) {
        const domain = raw.trim().toLowerCase();
        if (domain && /^[a-z0-9.-]{1,253}$/.test(domain) &&
            !domain.startsWith(".") && !domain.endsWith(".") &&
            !domain.includes("..") && !isProtected(domain)) blockedDomains.add(domain);
      }
    }).catch(() => {});
  browser.webRequest.onBeforeRequest.addListener(details => {
    let url;
    try { url = new URL(details.url); } catch (_) { return {}; }
    if (url.protocol !== "http:" && url.protocol !== "https:") return {};
    const host = url.hostname.toLowerCase().replace(/\.$/, "");
    if (!isProtected(host) && isBlocked(host)) return { cancel: true };
    const ytOrGoogle = host === "youtube.com" || host.endsWith(".youtube.com") ||
      host === "google.com" || host.endsWith(".google.com");
    if (ytOrGoogle && blockedPaths.some(path => url.pathname.toLowerCase().includes(path))) {
      return { cancel: true };
    }
    return {};
  }, { urls: ["http://*/*", "https://*/*"] }, ["blocking"]);
})();
