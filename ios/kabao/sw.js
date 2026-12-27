// 卡包記賬 (iPhone version): keeps the page and its readers on the phone so it opens without internet.
// Nothing the user types is ever sent anywhere; this only caches the app's own files.
const CACHE = "kabao-v1.7.1";
const SHELL = ["./", "index.html", "billimport.js", "manifest.webmanifest", "icon.png", "icon-512.png"];
self.addEventListener("install", e => { e.waitUntil(caches.open(CACHE).then(c => c.addAll(SHELL)).then(() => self.skipWaiting())); });
self.addEventListener("activate", e => { e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim())); });
self.addEventListener("fetch", e => {
  const u = new URL(e.request.url);
  if (e.request.method !== "GET" || u.origin !== location.origin) return;
  // app files: network first (so updates arrive), cache when offline; readers and models: cache first
  const heavy = /\/(tess|pdf)\/|xlsx\.full\.min\.js$/.test(u.pathname);
  e.respondWith(caches.open(CACHE).then(async c => {
    const hit = await c.match(e.request);
    if (heavy && hit) return hit;
    try { const r = await fetch(e.request); if (r.ok) c.put(e.request, r.clone()); return r; }
    catch (err) { if (hit) return hit; throw err; }
  }));
});
