import { GoogleLogin } from '@react-oauth/google';
import { Loader2 } from 'lucide-react';
import { useState } from 'react';
import { useAuth } from '../../hooks/useAuth';
import { extractErrorMessage } from '../../services/api';

export function isGoogleOAuthConfigured() {
  const clientId = import.meta.env.VITE_GOOGLE_CLIENT_ID;
  return Boolean(clientId && String(clientId).trim() && !String(clientId).trim().startsWith('YOUR_'));
}

export function GoogleSignInButton({ role, text = 'continue_with', onSuccess, onError }) {
  const { loginWithGoogle } = useAuth();
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState(null);

  if (!isGoogleOAuthConfigured()) {
    return null;
  }

  const handleCredential = async (credentialResponse) => {
    const idToken = credentialResponse?.credential;
    if (!idToken) {
      const msg = 'Google sign-in did not return an ID token. Please try again.';
      setError(msg);
      if (onError) onError(msg);
      return;
    }

    setError(null);
    setSubmitting(true);
    try {
      const user = await loginWithGoogle(idToken, role);
      if (onSuccess) onSuccess(user);
    } catch (err) {
      const msg = extractErrorMessage(err, 'Google authentication failed. Please try again.');
      setError(msg);
      if (onError) onError(msg);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="space-y-3">
      <div className="relative flex items-center py-1">
        <div className="flex-grow border-t border-[#E2E8F0]" />
        <span className="shrink mx-3 text-xs uppercase tracking-wider text-[#64748B]">or continue with</span>
        <div className="flex-grow border-t border-[#E2E8F0]" />
      </div>

      {submitting ? (
        <div className="w-full h-11 rounded-lg border border-[#CBD5E1] bg-slate-50 flex items-center justify-center gap-2 text-sm text-[#64748B]">
          <Loader2 className="w-4 h-4 animate-spin text-[#1677FF]" />
          <span>Signing in with Google...</span>
        </div>
      ) : (
        <div className="flex justify-center">
          <GoogleLogin
            onSuccess={handleCredential}
            onError={() => {
              const msg = 'Google sign-in popup was closed or failed.';
              setError(msg);
              if (onError) onError(msg);
            }}
            text={text}
            shape="rectangular"
            size="large"
            width="360"
            theme="outline"
          />
        </div>
      )}

      {error && (
        <div className="p-3 rounded-lg bg-red-50 border border-red-200 text-xs text-[#DC2626]">{error}</div>
      )}
    </div>
  );
}
