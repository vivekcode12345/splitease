import {
    createContext,
    useContext,
    useState,
    useEffect,
    useCallback,
    ReactNode,
} from 'react';
import { authApi } from '../api/auth';
import { setToken, removeToken, getToken } from '../api/client';
import type { UserInfo } from '../types';

interface AuthContextType {
    user: UserInfo | null;
    token: string | null;
    isLoading: boolean;
    isAuthenticated: boolean;
    login: (token: string, user: UserInfo) => void;
    register: (token: string, user: UserInfo) => void;
    logout: () => void;
    fetchUser: () => Promise<void>;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider = ({ children }: { children: ReactNode }) => {
    const [user, setUser] = useState<UserInfo | null>(null);
    const [isLoading, setIsLoading] = useState(true);

    const token = getToken();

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
        window.location.href = '/login';
    }, []);

    const fetchUser = useCallback(async () => {
        if (!token) {
            setIsLoading(false);
            return;
        }
        try {
            const userData = await authApi.me();
            setUser(userData);
        } catch {
            removeToken();
            setUser(null);
        } finally {
            setIsLoading(false);
        }
    }, [token]);

    useEffect(() => {
        fetchUser();
    }, [fetchUser]);

    if (isLoading) {
        return null;
    }

    return (
        <AuthContext.Provider
            value={{ user, token, isLoading, isAuthenticated, login, register, logout, fetchUser }}
        >
            {children}
        </AuthContext.Provider>
    );
};

export const useAuth = () => {
    const context = useContext(AuthContext);
    if (!context) {
        throw new Error('useAuth must be used within an AuthProvider');
    }
    return context;
};