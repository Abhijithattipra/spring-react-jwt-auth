import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { BrowserRouter } from 'react-router-dom';
import Register from '../components/Register';
import { AuthContext, type AuthContextType } from '../context/AuthContext';

function renderWithAuth(ui: React.ReactElement) {
  const auth: AuthContextType = {
    user: null,
    isAuthenticated: false,
    loading: false,
    login: vi.fn(),
    register: vi.fn(),
    logout: vi.fn(),
  };

  return render(
    <BrowserRouter>
      <AuthContext.Provider value={auth}>{ui}</AuthContext.Provider>
    </BrowserRouter>
  );
}

describe('Register', () => {
  it('renders the registration form', () => {
    renderWithAuth(<Register />);

    expect(screen.getByText('Create account')).toBeTruthy();
    expect(screen.getByLabelText('Full Name')).toBeTruthy();
    expect(screen.getByLabelText('Email')).toBeTruthy();
    expect(screen.getByLabelText('Password')).toBeTruthy();
    expect(screen.getByLabelText('Confirm Password')).toBeTruthy();
  });

  it('has a link to login page', () => {
    renderWithAuth(<Register />);

    expect(screen.getByText('Sign in')).toBeTruthy();
  });

  it('submit button is disabled when form is empty', () => {
    renderWithAuth(<Register />);

    const button = screen.getByRole('button', { name: 'Create account' });
    expect(button).toBeDisabled();
  });
});
