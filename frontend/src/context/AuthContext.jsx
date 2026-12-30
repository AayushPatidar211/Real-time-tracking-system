import { createContext, useCallback, useEffect, useState } from 'react';
import { tokenStorage } from '../services/api';
import { authService } from '../services/authService';
import { stompService } from '../services/stompService';

export const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(() => tokenStorage.getUser());
  const [loading, setLoading] = useState(() => Boolean(tokenStorage.getAccessToken()));

  const syncUser = useCallback(async () => {
    const token = tokenStorage.getAccessToken();
    if (!token) {
      setLoading(false);
      return;
    }
    try {
      const profile = await authService.me();
      setUser(profile);
    } catch {
      tokenStorage.clear();
      setUser(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    syncUser();
    const handleExpired = () => {
      stompService.disconnect();
      setUser(null);
    };
    window.addEventListener('rt:session-expired', handleExpired);
    return () => window.removeEventListener('rt:session-expired', handleExpired);
  }, [syncUser]);

  const register = async (payload) => {
    const data = await authService.register(payload);
    setUser(data.user);
    return data.user;
  };

  const login = async (payload) => {
    const data = await authService.login(payload);
    setUser(data.user);
    return data.user;
  };

  const loginWithGoogle = async (idToken, role) => {
    const data = await authService.googleAuth(idToken, role);
    setUser(data.user);
    return data.user;
  };

  const logout = async () => {
    stompService.disconnect();
    await authService.logout();
    setUser(null);
  };

  const updateProfile = async (payload) => {
    const updated = await authService.updateProfile(payload);
    setUser(updated);
    return updated;
  };

  const changePassword = async (payload) => {
    stompService.disconnect();
    await authService.changePassword(payload);
    setUser(null);
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        loading,
        isAuthenticated: Boolean(user),
        register,
        login,
        loginWithGoogle,
        logout,
        updateProfile,
        changePassword,
        refreshUser: syncUser,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}
