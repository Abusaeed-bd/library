// Caches only the app's own files, never book data. Always fetches the newest files when online.
const CACHE = 'library-v13';
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', e => e.waitUntil(self.clients.claim()));
self.addEventListener('fetch', e => {
  const url = new URL(e.request.url);
  if (e.request.method !== 'GET' || url.origin !== location.origin) return;
  // no-cache: ask the server each time, so files from different versions never mix
  e.respondWith(fetch(e.request, { cache: 'no-cache' }).then(res => {
    if (res.ok) { const copy = res.clone(); caches.open(CACHE).then(c => c.put(url.origin + url.pathname, copy)); }
    return res;
  }).catch(async () => (await caches.match(url.origin + url.pathname)) || Response.error()));
});
