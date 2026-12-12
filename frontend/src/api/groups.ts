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

  leave: async (groupId: number): Promise<void> => {
    await axios.delete(`/v1/groups/${groupId}/members/me`);
  },

  removeMember: async (groupId: number, userId: number): Promise<void> => {
    await axios.delete(`/v1/groups/${groupId}/members/${userId}`);
  },

  updateMemberRole: async (
    groupId: number,
    userId: number,
    role: "ADMIN" | "MEMBER",
  ): Promise<void> => {
    await axios.put(`/v1/groups/${groupId}/members/${userId}/role`, { role });
  },
};
export type { AxiosError };
