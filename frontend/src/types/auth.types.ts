export interface LoginRequest {
  email: string;
  password: string;
  rememberMe: boolean;
}

export interface RegisterRequest {
  name: string;
  email: string;
  password: string;
}

export interface LoginResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  user: UserDTO;
}

export interface UserDTO {
  id: number;
  email: string;
  name: string;
  roles: string[];
  createdAt: string;
}

export interface RefreshTokenRequest {
  refreshToken: string;
}

export interface RefreshTokenResponse {
  accessToken: string;
  tokenType: string;
}

export interface ErrorResponse {
  message: string;
  status: number;
  timestamp?: string;
  errors?: Record<string, string>;
}
