import { afterEach, describe, expect, it, vi } from "vitest";
import { render, screen } from "@testing-library/react";
import { groupsApi } from "../../api/groups";
import type { GroupResponse } from "../../types";
import { MembersTab } from "./MembersTab";

const group: GroupResponse = {
  id: 7,
  name: "Weekend trip",
  description: null,
  inviteCode: "TRIP1234",
  createdBy: 1,
  createdAt: "2026-01-01T00:00:00Z",
  updatedAt: "2026-01-01T00:00:00Z",
  memberCount: 2,
  userRole: "MEMBER",
  members: [
    {
      userId: 1,
      name: "Alice",
      email: "alice@example.com",
      role: "ADMIN",
      joinedAt: "2026-01-01T00:00:00Z",
    },
    {
      userId: 2,
      name: "Bob",
      email: "bob@example.com",
      role: "MEMBER",
      joinedAt: "2026-01-02T00:00:00Z",
    },
  ],
};

afterEach(() => {
  vi.restoreAllMocks();
});

const renderMembers = (userRole: "ADMIN" | "MEMBER") => {
  vi.spyOn(groupsApi, "get").mockResolvedValue(group);
  return render(
    <MembersTab
      groupId={group.id}
      currentUserId={2}
      userRole={userRole}
      onLeaveGroup={vi.fn()}
    />,
  );
};

describe("MembersTab permissions", () => {
  it("shows leave to members and hides admin actions", async () => {
    renderMembers("MEMBER");

    expect(await screen.findByText("Alice")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Leave group" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Make admin" })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Remove" })).not.toBeInTheDocument();
  });

  it("shows remove and promote controls to group admins", async () => {
    renderMembers("ADMIN");

    expect(await screen.findByRole("button", { name: "Make admin" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Remove" })).toBeInTheDocument();
  });
});
