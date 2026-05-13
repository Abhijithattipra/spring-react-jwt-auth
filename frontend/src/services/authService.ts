import api from './api';
import { tokenService } from './tokenService';
import type {
  LoginRequest,
  LoginResponse,
  RegisterRequest,
  RefreshTokenResponse,
  UserDTO,
} from '../types/auth.types';

export const authService = {
  async login(credentials: LoginRequest): Promise<LoginResponse> {
    const { data } = await api.post<LoginResponse>('/auth/login', credentials);

    tokenService.setAccessToken(data.accessToken);
    tokenService.setRefreshToken(data.refreshToken);

    return data;
  },

  async register(request: RegisterRequest): Promise<void> {
    await api.post('/auth/register', request);
  },

  async logout(): Promise<void> {
    try {
      await api.post('/auth/logout');
    } finally {
      tokenService.clearTokens();
    }
  },

  async refreshToken(): Promise<RefreshTokenResponse> {
    const refreshToken = tokenService.getRefreshToken();
    if (!refreshToken) {
      throw new Error('No refresh token available');
    }

    const { data } = await api.post<RefreshTokenResponse>('/auth/refresh', {
      refreshToken,
    });

    tokenService.setAccessToken(data.accessToken);
    return data;
  },

  async getCurrentUser(): Promise<UserDTO> {
    const { data } = await api.get<UserDTO>('/me');
    return data;
  },
};
