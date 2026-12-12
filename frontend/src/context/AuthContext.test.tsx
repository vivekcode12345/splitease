import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";

vi.mock("../api/auth", () => ({
  authApi: {
    me: vi.fn(),
    login: vi.fn(),
    register: vi.fn(),
    logout: vi.fn(),
    logoutAll: vi.fn(),
    changePassword: vi.fn(),
  },
}));

vi.mock("../api/client", () => {
  let token: string | null = null;
  return {
    getToken: () => token,
    setToken: (value: string) => {
      token = value;
    },
    removeToken: () => {
      token = null;
    },
    clearLegacyStoredToken: vi.fn(() => {
      localStorage.removeItem("splitease_token");
    }),
    refreshAccessToken: vi.fn(),
    setSessionExpiredHandler: vi.fn(),
  };
});

import { authApi } from "../api/auth";
import {
  clearLegacyStoredToken,
  refreshAccessToken,
} from "../api/client";
import { AuthProvider } from "./AuthContext";
import { useAuth } from "./useAuth";

const Probe = () => {
  const { user, isAuthenticated, logout } = useAuth();
  return (
    <div>
      <span>{user ? user.email : "anonymous"}</span>
      <span>{isAuthenticated ? "signed-in" : "signed-out"}</span>
      <button type="button" onClick={() => void logout()}>
        Sign out
      </button>
    </div>
  );
};

const renderProvider = () =>
  render(
    <AuthProvider>
      <Probe />
    </AuthProvider>,
  );

beforeEach(() => {
  vi.clearAllMocks();
  localStorage.clear();
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe("session restore", () => {
  it("removes the legacy token, refreshes, and loads the user", async () => {
    localStorage.setItem("splitease_token", "legacy-token");
    vi.mocked(refreshAccessToken).mockResolvedValue("restored-token");
    vi.mocked(authApi.me).mockResolvedValue({
      id: 1,
      name: "Restored User",
      email: "restored@example.com",
    });

    renderProvider();

    expect(
      await screen.findByText("restored@example.com"),
    ).toBeInTheDocument();
    expect(screen.getByText("signed-in")).toBeInTheDocument();
    expect(clearLegacyStoredToken).toHaveBeenCalled();
    expect(localStorage.getItem("splitease_token")).toBeNull();
    expect(refreshAccessToken).toHaveBeenCalledTimes(1);
    expect(authApi.me).toHaveBeenCalledTimes(1);
  });

  it("shows signed-out state when refresh returns no token", async () => {
    vi.mocked(refreshAccessToken).mockResolvedValue(null);

    renderProvider();

    expect(await screen.findByText("anonymous")).toBeInTheDocument();
    expect(screen.getByText("signed-out")).toBeInTheDocument();
    expect(authApi.me).not.toHaveBeenCalled();
  });
});

describe("logout", () => {
  it("calls the logout endpoint and clears the user", async () => {
    vi.mocked(refreshAccessToken).mockResolvedValue("restored-token");
    vi.mocked(authApi.me).mockResolvedValue({
      id: 1,
      name: "Restored User",
      email: "restored@example.com",
    });
    vi.mocked(authApi.logout).mockResolvedValue(undefined);

    renderProvider();
    expect(
      await screen.findByText("restored@example.com"),
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Sign out" }));

    await waitFor(() =>
      expect(screen.getByText("signed-out")).toBeInTheDocument(),
    );
    expect(authApi.logout).toHaveBeenCalledTimes(1);
    expect(screen.getByText("anonymous")).toBeInTheDocument();
  });
});
