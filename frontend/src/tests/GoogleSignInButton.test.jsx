import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AuthContext } from '../context/AuthContext';
import { GoogleSignInButton } from '../components/auth/GoogleSignInButton';

vi.mock('@react-oauth/google', () => ({
  GoogleLogin: ({ onSuccess, onError, text }) => (
    <div data-testid="mock-google-login" data-text={text}>
      <button type="button" onClick={() => onSuccess({ credential: 'mock-id-token-123' })}>
        Mock Google Login Button
      </button>
      <button type="button" onClick={() => onError()}>
        Mock Google Error Trigger
      </button>
    </div>
  ),
}));

describe('GoogleSignInButton', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.clearAllMocks();
  });

  it('hides cleanly when VITE_GOOGLE_CLIENT_ID is unset', () => {
    vi.stubEnv('VITE_GOOGLE_CLIENT_ID', '');
    const { container } = render(
      <AuthContext.Provider value={{ loginWithGoogle: vi.fn() }}>
        <GoogleSignInButton role="PASSENGER" text="signin_with" />
      </AuthContext.Provider>
    );
    expect(container.firstChild).toBeNull();
  });

  it('calls loginWithGoogle and onSuccess when configured and credential is returned', async () => {
    vi.stubEnv('VITE_GOOGLE_CLIENT_ID', '123456.apps.googleusercontent.com');
    const loginWithGoogle = vi.fn().mockResolvedValue({ id: 'u1', role: 'DRIVER' });
    const onSuccess = vi.fn();

    render(
      <AuthContext.Provider value={{ loginWithGoogle }}>
        <GoogleSignInButton role="DRIVER" text="signup_with" onSuccess={onSuccess} />
      </AuthContext.Provider>
    );

    expect(screen.getByText(/or continue with/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Mock Google Login Button/i }));

    await waitFor(() => {
      expect(loginWithGoogle).toHaveBeenCalledWith('mock-id-token-123', 'DRIVER');
      expect(onSuccess).toHaveBeenCalledWith({ id: 'u1', role: 'DRIVER' });
    });
  });

  it('surfaces backend error message when Google authentication fails', async () => {
    vi.stubEnv('VITE_GOOGLE_CLIENT_ID', '123456.apps.googleusercontent.com');
    const loginWithGoogle = vi.fn().mockRejectedValue({
      response: { data: { message: 'Invalid or expired Google ID token' } },
    });

    render(
      <AuthContext.Provider value={{ loginWithGoogle }}>
        <GoogleSignInButton role="PASSENGER" />
      </AuthContext.Provider>
    );

    fireEvent.click(screen.getByRole('button', { name: /Mock Google Login Button/i }));

    await waitFor(() => {
      expect(screen.getByText('Invalid or expired Google ID token')).toBeInTheDocument();
    });
  });
});
