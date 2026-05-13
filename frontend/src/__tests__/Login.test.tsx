import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { BrowserRouter } from 'react-router-dom';
import Login from '../components/Login';
import { AuthContext, type AuthContextType } from '../context/AuthContext';

function renderWithAuth(ui: React.ReactElement, authOverrides: Partial<AuthContextType> = {}) {
  const defaultAuth: AuthContextType = {
    user: null,
    isAuthenticated: false,
    loading: false,
    login: vi.fn(),
    register: vi.fn(),
    logout: vi.fn(),
    ...authOverrides,
  };

  return render(
    <BrowserRouter>
      <AuthContext.Provider value={defaultAuth}>{ui}</AuthContext.Provider>
    </BrowserRouter>
  );
}

describe('Login', () => {
  it('renders the login form', () => {
    renderWithAuth(<Login />);

    expect(screen.getByText('Welcome back')).toBeTruthy();
    expect(screen.getByLabelText('Email')).toBeTruthy();
    expect(screen.getByLabelText('Password')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Sign in' })).toBeTruthy();
  });

  it('has a link to register page', () => {
    renderWithAuth(<Login />);

    expect(screen.getByText('Sign up')).toBeTruthy();
  });

  it('has a forgot password link', () => {
    renderWithAuth(<Login />);

    expect(screen.getByText('Forgot password?')).toBeTruthy();
  });

  it('submit button is disabled when form is empty', () => {
    renderWithAuth(<Login />);

    const button = screen.getByRole('button', { name: 'Sign in' });
    expect(button).toBeDisabled();
  });
});
