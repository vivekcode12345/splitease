import axios, { AxiosError } from './client';

const API_BASE = 'http://localhost:8080/api';

export const expensesApi = {
  create: async (groupId: number, data: {
    description: string;
    totalAmount: number;
    paidById: number;
    splitType: 'EQUAL' | 'EXACT' | 'PERCENTAGE';
    category: string;
    splits: { userId: number; owedAmount?: number; percentage?: number }[];
  }) => {
    const res = await axios.post(`${API_BASE}/expenses`, data);
    return res.data;
  },

  list: async (): Promise<any> => {
    const res = await axios.get(`${API_BASE}/expenses`);
    return res.data;
  },

  get: async (expenseId: number) => {
    const res = await axios.get(`${API_BASE}/expenses/${expenseId}`);
    return res.data;
  },

  update: async (expenseId: number, data: any) => {
    const res = await axios.put(`${API_BASE}/expenses/${expenseId}`, data);
    return res.data;
  },

  delete: async (expenseId: number) => {
    const res = await axios.delete(`${API_BASE}/expenses/${expenseId}`);
    return res.data;
  },
};

export type { AxiosError };