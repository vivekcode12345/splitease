import {
  useState,
  useEffect,
  useCallback,
  ReactNode,
} from "react";
import { authApi } from "../api/auth";
import { setToken, removeToken, getToken } from "../api/client";
import type { UserInfo } from "../types";
import { AuthContext } from "./AuthContextDefinition";

export const AuthProvider = ({ children }: { children: ReactNode }) => {
  const [user, setUser] = useState<UserInfo | null>(null);
  const [isLoading, setIsLoading] = useState(() => Boolean(getToken()));

  const token = getToken();
  const loading = Boolean(token) && isLoading;

  const isAuthenticated = !!token && !!user;

  const login = useCallback((token: string, user: UserInfo) => {
    setToken(token);
    setUser(user);
  }, []);

  const register = useCallback((token: string, user: UserInfo) => {
    setToken(token);
    setUser(user);
  }, []);

  const logout = useCallback(() => {
    removeToken();
    setUser(null);
    window.location.href = "/login";
  }, []);

  const fetchUserData = useCallback(() => authApi.me(), []);

  const fetchUser = useCallback(async () => {
    if (!token) return;
    try {
      const userData = await fetchUserData();
      setUser(userData);
    } catch {
      removeToken();
      setUser(null);
    } finally {
      setIsLoading(false);
    }
  }, [fetchUserData, token]);

  useEffect(() => {
    if (!token) return;
    let active = true;
    fetchUserData()
      .then((userData) => {
        if (active) setUser(userData);
      })
      .catch(() => {
        if (active) {
          removeToken();
          setUser(null);
        }
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });
    return () => {
      active = false;
    };
  }, [fetchUserData, token]);

  if (loading) {
    return null;
  }

  return (
    <AuthContext.Provider
      value={{
        user,
        token,
        isLoading: loading,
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
