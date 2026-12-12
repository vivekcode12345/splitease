import axios from "axios";
import apiClient, { API_BASE, removeToken, setToken } from "./client";

const cookieRequestConfig = {
  headers: {
    "Content-Type": "application/json",
    "X-Requested-With": "splitease",
  },
  withCredentials: true,
};

export const authApi = {
  login: async (data: { email: string; password: string }) => {
    const res = await axios.post(`${API_BASE}/auth/login`, data, {
      withCredentials: true,
    });
    const { token, user } = res.data;
    setToken(token);
    return { token, user };
  },

  register: async (data: { name: string; email: string; password: string }) => {
    const res = await axios.post(`${API_BASE}/auth/register`, data, {
      withCredentials: true,
    });
    const { token, user } = res.data;
    setToken(token);
    return { token, user };
  },

  me: async () => {
    const res = await apiClient.get("/auth/me");
    return res.data;
  },

  logout: async () => {
    try {
      await axios.post(`${API_BASE}/auth/logout`, {}, cookieRequestConfig);
    } finally {
      removeToken();
    }
  },

  logoutAll: async () => {
    try {
      await apiClient.post("/auth/logout-all", {});
    } finally {
      removeToken();
    }
  },

  changePassword: async (data: {
    currentPassword: string;
    newPassword: string;
  }) => {
    try {
      await apiClient.post("/auth/change-password", data);
    } finally {
      removeToken();
    }
  },
};
