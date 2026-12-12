import axios from "./client";
import type { ActivityResponse, PageEnvelope } from "../types";

export const activityApi = {
  list: async (
    groupId: number,
    page: number,
    size = 20,
  ): Promise<PageEnvelope<ActivityResponse>> => {
    const res = await axios.get(`/v1/groups/${groupId}/activity`, {
      params: { page, size },
    });
    return res.data;
  },
};
