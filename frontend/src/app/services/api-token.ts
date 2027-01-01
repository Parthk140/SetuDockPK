import { Injectable } from '@angular/core';
import { HttpEvent, HttpHandler, HttpInterceptor, HttpRequest } from '@angular/common/http';
import { Observable } from 'rxjs';

/**
 * Per-launch API token issued by the backend (see LocalAccessSecurityFilter).
 * Every /api call must carry it; it is fetched once before the app bootstraps.
 */
export const API_TOKEN_HEADER = 'X-SetuDock-Token';

let apiToken = '';

export function getApiToken(): string {
  return apiToken;
}

/** Loads the token. Wired as an APP_INITIALIZER so it is ready before any request. */
export function loadApiToken(): () => Promise<void> {
  return () =>
    fetch('/api/session/token', { cache: 'no-store' })
      .then(r => (r.ok ? r.json() : Promise.reject(new Error(`HTTP ${r.status}`))))
      .then(body => { apiToken = body?.token ?? ''; })
      .catch(err => console.error('Failed to obtain API token', err));
}

function isApiUrl(url: string): boolean {
  return url.startsWith('/api/') || url.startsWith(`${window.location.origin}/api/`);
}

/** Headers for raw fetch() calls to the API. */
export function apiHeaders(extra: Record<string, string> = {}): Record<string, string> {
  return { ...extra, [API_TOKEN_HEADER]: apiToken };
}

/**
 * Appends the token as a query parameter. Needed where custom headers can't be set,
 * e.g. EventSource streams and plain download links.
 */
export function withApiToken(url: string): string {
  const sep = url.includes('?') ? '&' : '?';
  return `${url}${sep}token=${encodeURIComponent(apiToken)}`;
}

@Injectable()
export class ApiTokenInterceptor implements HttpInterceptor {
  intercept(req: HttpRequest<unknown>, next: HttpHandler): Observable<HttpEvent<unknown>> {
    if (apiToken && isApiUrl(req.url)) {
      req = req.clone({ setHeaders: { [API_TOKEN_HEADER]: apiToken } });
    }
    return next.handle(req);
  }
}
