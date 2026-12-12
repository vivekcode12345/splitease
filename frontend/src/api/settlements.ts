import axios, { AxiosError } from "./client";
import type { PageEnvelope, SettlementResponse } from "../types";

export const settlementsApi = {
  list: async (groupId: number, page: number, size = 20): Promise<PageEnvelope<SettlementResponse>> => {
    const res = await axios.get(`/v1/groups/${groupId}/settlements`, {
      params: { page, size },
    });
    return res.data;
  },

  create: async (
    groupId: number,
    data: {
      payerId: number;
      payeeId: number;
      amount: number;
      notes?: string;
    },
    idempotencyKey: string,
  ) => {
    const res = await axios.post(`/v1/groups/${groupId}/settlements`, data, {
      headers: { "Idempotency-Key": idempotencyKey },
    });
    return res.data;
  },

  getBalances: async (groupId: number) => {
    const res = await axios.get(`/v1/groups/${groupId}/balances`);
    return res.data;
  },

  simplifyDebts: async (groupId: number) => {
    const res = await axios.get(`/v1/groups/${groupId}/balances/simplify`);
    return res.data;
  },
};
export type { AxiosError };
