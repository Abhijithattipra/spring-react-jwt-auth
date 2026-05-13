import {
  createContext,
  useCallback,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { authService } from '../services/authService';
import { tokenService } from '../services/tokenService';
import type { LoginRequest, RegisterRequest, UserDTO } from '../types/auth.types';

export interface AuthContextType {
  user: UserDTO | null;
  isAuthenticated: boolean;
  loading: boolean;
  login: (credentials: LoginRequest) => Promise<void>;
  register: (data: RegisterRequest) => Promise<void>;
  logout: () => Promise<void>;
}

export const AuthContext = createContext<AuthContextType | undefined>(undefined);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserDTO | null>(null);
  const [loading, setLoading] = useState(true);

  // On mount, try to restore the session using the refresh token
  useEffect(() => {
    const initAuth = async () => {
      const refreshToken = tokenService.getRefreshToken();
      if (!refreshToken) {
        setLoading(false);
        return;
      }

      try {
        await authService.refreshToken();
        const currentUser = await authService.getCurrentUser();
        setUser(currentUser);
      } catch {
        tokenService.clearTokens();
      } finally {
        setLoading(false);
      }
    };

    initAuth();
  }, []);

  // Set up a silent refresh interval (refresh 2 min before expiry)
  useEffect(() => {
    if (!user) return;

    const interval = setInterval(async () => {
      const token = tokenService.getAccessToken();
      if (token && tokenService.isTokenExpired(token)) {
        try {
          await authService.refreshToken();
        } catch {
          setUser(null);
          tokenService.clearTokens();
        }
      }
    }, 60_000); // Check every minute

    return () => clearInterval(interval);
  }, [user]);

  const login = useCallback(async (credentials: LoginRequest) => {
    const response = await authService.login(credentials);
    setUser(response.user);
  }, []);

  const register = useCallback(async (data: RegisterRequest) => {
    await authService.register(data);
  }, []);

  const logout = useCallback(async () => {
    await authService.logout();
    setUser(null);
  }, []);

  const value = useMemo<AuthContextType>(
    () => ({
      user,
      isAuthenticated: !!user,
      loading,
      login,
      register,
      logout,
    }),
    [user, loading, login, register, logout]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
