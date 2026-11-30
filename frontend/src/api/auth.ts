import axios from "axios";
import type { AxiosError } from "axios";
import type { InternalAxiosRequestConfig } from "axios";

import { getToken, setToken, removeToken } from "./client";

const API_BASE = "http://localhost:8080/api";

const TOKEN_KEY = "splitease_token";

export const authApi = {
    login: async (data: { email: string; password: string }) => {
        const res = await axios.post(`${API_BASE}/auth/login`, data);
        const { token, user } = res.data;
        setToken(token);
        return { token, user };
    },

    register: async (data: { name: string; email: string; password: string }) => {
        const res = await axios.post(`${API_BASE}/auth/register`, data);
        const { token, user } = res.data;
        setToken(token);
        return { token, user };
    },

    me: async () => {
        const res = await axios.get(`${API_BASE}/auth/me`, {
            headers: {
                Authorization: `Bearer ${localStorage.getItem(TOKEN_KEY)}`,
            },
        });
        return res.data;
    },
};
