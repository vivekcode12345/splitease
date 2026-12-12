import axios, { AxiosError } from "./client";
import type { CreateExpenseRequest, ExpenseResponse, UpdateExpenseRequest } from "../types";

export const expensesApi = {
  create: async (groupId: number, data: CreateExpenseRequest, idempotencyKey: string): Promise<ExpenseResponse> => {
    const res = await axios.post(`/v1/groups/${groupId}/expenses`, data, {
      headers: { "Idempotency-Key": idempotencyKey },
    });
    return res.data;
  },

  update: async (
    groupId: number,
    expenseId: number,
    data: UpdateExpenseRequest,
  ): Promise<ExpenseResponse> => {
    const res = await axios.put(`/v1/groups/${groupId}/expenses/${expenseId}`, data);
    return res.data;
  },

  list: async (groupId: number): Promise<ExpenseResponse[]> => {
    const res = await axios.get(`/v1/groups/${groupId}/expenses`);
    return res.data;
  },

  delete: async (groupId: number, expenseId: number) => {
    const res = await axios.delete(`/v1/groups/${groupId}/expenses/${expenseId}`);
    return res.data;
  },
};

export type { AxiosError };
