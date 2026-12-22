const CACHE_NAME = 'clinic-web-shell-v1'

async function cacheAppShell() {
  const cache = await caches.open(CACHE_NAME)
  const response = await fetch('/index.html', { cache: 'no-store' })
  const html = await response.clone().text()
  await cache.put('/index.html', response)
  const entryAssets = [...html.matchAll(/(?:src|href)="(\/assets\/[^"]+)"/g)]
    .map(match => match[1])
  await Promise.all(entryAssets.map(asset => cacheEntryAsset(cache, asset)))
}

async function cacheEntryAsset(cache, asset) {
  try {
    const response = await fetch(asset)
    if (!response.ok) return
    const source = asset.endsWith('.js') ? await response.clone().text() : ''
    await cache.put(asset, response)
    if (!source) return
    const errorIllustrations = [...new Set(
      source.match(/\/assets\/empty-state-[A-Za-z0-9_-]+\.webp/g) || []
    )]
    await Promise.all(errorIllustrations.map(async illustration => {
      try {
        const imageResponse = await fetch(illustration)
        if (imageResponse.ok) await cache.put(illustration, imageResponse)
      } catch {
        // 单张插画缓存失败不应阻断离线应用壳安装。
      }
    }))
  } catch {
    // 静态入口资产校验失败时，在线业务仍可继续使用。
  }
}

self.addEventListener('install', (event) => {
  event.waitUntil(cacheAppShell().then(() => self.skipWaiting()))
})

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then(keys => Promise.all(keys.filter(key => key !== CACHE_NAME).map(key => caches.delete(key))))
      .then(() => self.clients.claim())
  )
})

self.addEventListener('fetch', (event) => {
  const request = event.request
  if (request.method !== 'GET') return

  const url = new URL(request.url)
  if (url.origin !== self.location.origin || url.pathname.startsWith('/api/')) return

  if (request.mode === 'navigate') {
    event.respondWith(
      fetch(request)
        .then(async response => {
          if (response.ok) {
            const cache = await caches.open(CACHE_NAME)
            await cache.put('/index.html', response.clone())
          }
          return response
        })
        .catch(async () => {
          const cache = await caches.open(CACHE_NAME)
          return cache.match('/index.html') || Response.error()
        })
    )
    return
  }

  event.respondWith(
    caches.open(CACHE_NAME).then(async cache => {
      const cached = await cache.match(request, { ignoreVary: true })
        || await cache.match(url.pathname, { ignoreVary: true })
      if (cached) return cached
      try {
        const response = await fetch(request)
        if (response.ok) await cache.put(request, response.clone())
        return response
      } catch {
        return Response.error()
      }
    })
  )
})
