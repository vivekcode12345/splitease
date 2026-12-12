import { AuthProvider } from "../context/AuthContext";
import { authApi } from "../api/auth";
import Login from "./Login";
import { fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";

afterEach(() => {
  vi.restoreAllMocks();
  localStorage.clear();
});

const renderLogin = () =>
  render(
    <MemoryRouter>
      <AuthProvider>
        <Login />
      </AuthProvider>
    </MemoryRouter>,
  );

describe("Login validation", () => {
  it("requires both email and password", async () => {
    renderLogin();

    fireEvent.click(await screen.findByRole("button", { name: "Sign in" }));

    expect(screen.getByText("Email is required")).toBeInTheDocument();
    expect(screen.getByText("Password is required")).toBeInTheDocument();
  });

  it("rejects malformed email without attempting login", async () => {
    const login = vi.spyOn(authApi, "login");
    renderLogin();

    await screen.findByRole("button", { name: "Sign in" });
    fireEvent.change(screen.getByPlaceholderText("name@company.com"), {
      target: { value: "invalid-email" },
    });
    fireEvent.change(screen.getByPlaceholderText("••••••••"), {
      target: { value: "password" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Sign in" }));

    expect(screen.getByText("Invalid email format")).toBeInTheDocument();
    expect(login).not.toHaveBeenCalled();
  });
});
