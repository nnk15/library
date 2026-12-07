let registration: Promise<ServiceWorkerRegistration | null> | undefined;

export function registerOfflineReader() {
  if (typeof navigator === 'undefined' || !('serviceWorker' in navigator)) return Promise.resolve(null);
  registration ??= navigator.serviceWorker.register('/sw.js', { scope: '/', updateViaCache: 'none' })
    .catch(() => {
      registration = undefined;
      return null;
    });
  return registration;
}

export async function saveOfflineChapter(bookSlug: string, chapterSlug: string): Promise<boolean> {
  const registered = await registerOfflineReader();
  if (!registered) return false;
  return new Promise<boolean>((resolve) => {
    const channel = new MessageChannel();
    const timer = window.setTimeout(() => finish(false), 12_000);
    function finish(saved: boolean) {
      window.clearTimeout(timer);
      channel.port1.close();
      resolve(saved);
    }
    channel.port1.onmessage = (event: MessageEvent<{ saved: boolean }>) => finish(event.data.saved === true);
    void navigator.serviceWorker.ready.then((ready) => {
      const worker = navigator.serviceWorker.controller ?? ready.active;
      if (worker) worker.postMessage({ type: 'CACHE_PUBLIC_CHAPTER', bookSlug, chapterSlug }, [channel.port2]);
      else finish(false);
    }).catch(() => finish(false));
  });
}
