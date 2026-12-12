import axios from "axios";
import apiClient, { API_BASE, setToken } from "./client";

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
    const res = await apiClient.get("/auth/me");
    return res.data;
  },
};
