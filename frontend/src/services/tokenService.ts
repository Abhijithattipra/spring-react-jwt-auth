/**
 * In-memory token storage for security.
 * Access tokens are never stored in localStorage to prevent XSS attacks.
 * Refresh tokens are stored in sessionStorage as a fallback
 * (ideally use HttpOnly cookies set by the backend in production).
 */

let accessToken: string | null = null;

export const tokenService = {
  getAccessToken(): string | null {
    return accessToken;
  },

  setAccessToken(token: string): void {
    accessToken = token;
  },

  getRefreshToken(): string | null {
    return sessionStorage.getItem('refreshToken');
  },

  setRefreshToken(token: string): void {
    sessionStorage.setItem('refreshToken', token);
  },

  clearTokens(): void {
    accessToken = null;
    sessionStorage.removeItem('refreshToken');
  },

  isTokenExpired(token: string): boolean {
    try {
      const payload = JSON.parse(atob(token.split('.')[1]));
      // Check if token expires within the next 60 seconds
      return payload.exp * 1000 < Date.now() + 60_000;
    } catch {
      return true;
    }
  },

  getTokenPayload(token: string): Record<string, unknown> | null {
    try {
      return JSON.parse(atob(token.split('.')[1]));
    } catch {
      return null;
    }
  },
};
