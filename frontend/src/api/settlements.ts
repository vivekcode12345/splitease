import axios, { AxiosError } from "./client";

export const settlementsApi = {
    list: async (): Promise<any> => {
        const res = await axios.get("/v1/settlements");
        return res.data;
    },

    create: async (data: { payerId: number; payeeId: number; amount: number; notes?: string }) => {
        const res = await axios.post("/v1/settlements", data);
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
