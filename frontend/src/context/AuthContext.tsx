import {
  useState,
  useEffect,
  useCallback,
  ReactNode,
} from "react";
import { authApi } from "../api/auth";
import {
  clearLegacyStoredToken,
  refreshAccessToken,
  removeToken,
  getToken,
  setSessionExpiredHandler,
  setToken,
} from "../api/client";
import type { UserInfo } from "../types";
import { AuthContext } from "./AuthContextDefinition";

export const AuthProvider = ({ children }: { children: ReactNode }) => {
  const [user, setUser] = useState<UserInfo | null>(null);
  const [isLoading, setIsLoading] = useState(true);

  const token = getToken();
  const isAuthenticated = !!user;

  const login = useCallback((tokenValue: string, userInfo: UserInfo) => {
    setToken(tokenValue);
    setUser(userInfo);
    setIsLoading(false);
  }, []);

  const register = useCallback((tokenValue: string, userInfo: UserInfo) => {
    setToken(tokenValue);
    setUser(userInfo);
    setIsLoading(false);
  }, []);

  const logout = useCallback(async () => {
    try {
      await authApi.logout();
    } catch {
      removeToken();
    }
    setUser(null);
    window.location.href = "/login";
  }, []);

  const fetchUser = useCallback(async () => {
    try {
      setUser(await authApi.me());
    } catch {
      removeToken();
      setUser(null);
    }
  }, []);

  useEffect(() => {
    setSessionExpiredHandler(() => {
      setUser(null);
    });
    return () => {
      setSessionExpiredHandler(null);
    };
  }, []);

  useEffect(() => {
    clearLegacyStoredToken();
    let active = true;
    refreshAccessToken()
      .then(async (restoredToken) => {
        if (!active) return;
        if (restoredToken) {
          try {
            const userData = await authApi.me();
            if (active) setUser(userData);
          } catch {
            if (active) {
              removeToken();
              setUser(null);
            }
          }
        }
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  if (isLoading) {
    return (
      <div className="flex min-h-screen items-center justify-center text-sm text-muted">
        Loading…
      </div>
    );
  }

  return (
    <AuthContext.Provider
      value={{
        user,
        token,
        isLoading,
        isAuthenticated,
        login,
        register,
        logout,
        fetchUser,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};
