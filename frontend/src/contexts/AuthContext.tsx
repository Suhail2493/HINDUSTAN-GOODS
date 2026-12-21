"use client";

import React, { createContext, useCallback, useContext, useEffect, useState } from "react";
import { clearAuthTokens, getAccessToken, hasGuestCartItems, setAuthTokens, setGuestCartDirty } from "@/lib/api";
import { accountService, authService, cartService } from "@/services";
import type { AuthResponse, UserDto } from "@/types";

interface AuthContextValue {
  user: UserDto | null;
  loading: boolean;
  setSession: (auth: AuthResponse) => Promise<void>;
  refreshUser: () => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue>({
  user: null,
  loading: true,
  setSession: async () => undefined,
  refreshUser: async () => undefined,
  logout: async () => undefined,
});

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<UserDto | null>(null);
  const [loading, setLoading] = useState(true);

  const refreshUser = useCallback(async () => {
    const token = getAccessToken();
    if (!token) {
      setUser(null);
      setLoading(false);
      return;
    }
    try {
      const profile = await accountService.getProfile();
      setUser(profile);
    } catch {
      clearAuthTokens();
      setUser(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refreshUser();
  }, [refreshUser]);

  const setSession = useCallback(async (auth: AuthResponse) => {
    setAuthTokens(auth.accessToken, auth.refreshToken);
    if (hasGuestCartItems()) {
      try {
        await cartService.mergeGuestCart();
      } catch {
        // Guest cart merge is best-effort
      } finally {
        setGuestCartDirty(false);
      }
    }
    setUser(auth.user);
  }, []);

  const logout = useCallback(async () => {
    await authService.logout();
    clearAuthTokens();
    setUser(null);
  }, []);

  return (
    <AuthContext.Provider value={{ user, loading, setSession, refreshUser, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export const useAuth = () => useContext(AuthContext);
