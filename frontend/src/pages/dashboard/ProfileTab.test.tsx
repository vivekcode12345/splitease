import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";

const mocks = vi.hoisted(() => ({
  logout: vi.fn(),
}));

vi.mock("../../api/auth", () => ({
  authApi: {
    changePassword: vi.fn(),
    logoutAll: vi.fn(),
  },
}));

vi.mock("../../context/useAuth", () => ({
  useAuth: () => ({
    user: { id: 1, name: "Profile User", email: "profile@example.com" },
    logout: mocks.logout,
  }),
}));

import { authApi } from "../../api/auth";
import { ProfileTab } from "./ProfileTab";

beforeEach(() => {
  vi.clearAllMocks();
  mocks.logout.mockResolvedValue(undefined);
});

afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

const fillPasswordForm = () => {
  fireEvent.change(screen.getByLabelText("Current password"), {
    target: { value: "valid-password" },
  });
  fireEvent.change(screen.getByLabelText("New password"), {
    target: { value: "brand-new-password-1" },
  });
  fireEvent.change(screen.getByLabelText("Confirm new password"), {
    target: { value: "brand-new-password-1" },
  });
};

describe("ProfileTab", () => {
  it("rejects mismatched new passwords without calling the API", () => {
    vi.mocked(authApi.changePassword).mockResolvedValue(undefined);
    render(<ProfileTab />);
    fillPasswordForm();
    fireEvent.change(screen.getByLabelText("Confirm new password"), {
      target: { value: "different-password-1" },
    });

    fireEvent.click(screen.getByRole("button", { name: "Change password" }));

    expect(screen.getByText("New passwords do not match.")).toBeInTheDocument();
    expect(authApi.changePassword).not.toHaveBeenCalled();
  });

  it("changes the password and logs out so the user signs in again", async () => {
    vi.mocked(authApi.changePassword).mockResolvedValue(undefined);
    render(<ProfileTab />);
    fillPasswordForm();

    fireEvent.click(screen.getByRole("button", { name: "Change password" }));

    await waitFor(() => expect(authApi.changePassword).toHaveBeenCalledTimes(1));
    expect(authApi.changePassword).toHaveBeenCalledWith({
      currentPassword: "valid-password",
      newPassword: "brand-new-password-1",
    });
    await waitFor(() => expect(mocks.logout).toHaveBeenCalledTimes(1));
  });

  it("logs out of all devices after confirmation", async () => {
    vi.stubGlobal("confirm", vi.fn(() => true));
    vi.mocked(authApi.logoutAll).mockResolvedValue(undefined);
    render(<ProfileTab />);

    fireEvent.click(screen.getByRole("button", { name: "Log out of all devices" }));

    await waitFor(() => expect(authApi.logoutAll).toHaveBeenCalledTimes(1));
    await waitFor(() => expect(mocks.logout).toHaveBeenCalledTimes(1));
  });
});
