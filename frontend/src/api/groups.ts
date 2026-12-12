import axios, { AxiosError } from "./client";
import type { GroupResponse } from "../types";

export const groupsApi = {
  list: async (): Promise<any> => {
    const res = await axios.get("/v1/groups");
    return res.data;
  },

  create: async (data: { name: string; description?: string }) => {
    const res = await axios.post("/v1/groups", data);
    return res.data;
  },

  join: async (data: { inviteCode: string }) => {
    const res = await axios.post("/v1/groups/join", data);
    return res.data;
  },

  get: async (groupId: number): Promise<GroupResponse> => {
    const res = await axios.get(`/v1/groups/${groupId}`);
    return res.data;
  },
};
export type { AxiosError };
