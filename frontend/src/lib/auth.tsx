import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { api, startupStorage, tokenStorage } from "./api";
import type { User } from "../types";

interface AuthContextValue {
  user: User | null;
  token: string | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (payload: { email: string; password: string; full_name: string }) => Promise<void>;
  logout: () => void;
  refreshUser: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [token, setToken] = useState<string | null>(() => tokenStorage.get());
  const [user, setUser] = useState<User | null>(null);
  const [isLoading, setIsLoading] = useState(Boolean(tokenStorage.get()));

  const logout = useCallback(() => {
    tokenStorage.clear();
    startupStorage.clear();
    setToken(null);
    setUser(null);
  }, []);

  const refreshUser = useCallback(async () => {
    if (!tokenStorage.get()) {
      setUser(null);
      setIsLoading(false);
      return;
    }
    setIsLoading(true);
    try {
      const currentUser = await api.auth.me();
      setUser(currentUser);
    } catch {
      logout();
    } finally {
      setIsLoading(false);
    }
  }, [logout]);

  useEffect(() => {
    void refreshUser();
  }, [refreshUser]);

  const login = useCallback(async (email: string, password: string) => {
    const result = await api.auth.login(email, password);
    if (!result.access_token) {
      throw new Error("Login succeeded but no access token was returned");
    }
    tokenStorage.set(result.access_token);
    if (result.refresh_token) tokenStorage.setRefresh(result.refresh_token);
    setToken(result.access_token);
    if (result.user) {
      setUser(result.user);
    } else {
      setUser(await api.auth.me());
    }
  }, []);

  const register = useCallback(async (payload: { email: string; password: string; full_name: string }) => {
    const result = await api.auth.register(payload);
    if (!result.access_token) {
      throw new Error("Registration succeeded but no access token was returned");
    }
    tokenStorage.set(result.access_token);
    if (result.refresh_token) tokenStorage.setRefresh(result.refresh_token);
    setToken(result.access_token);
    setUser(result.user ?? (await api.auth.me()));
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      token,
      isAuthenticated: Boolean(token),
      isLoading,
      login,
      register,
      logout,
      refreshUser,
    }),
    [isLoading, login, logout, refreshUser, register, token, user],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuth must be used inside AuthProvider");
  }
  return context;
}
