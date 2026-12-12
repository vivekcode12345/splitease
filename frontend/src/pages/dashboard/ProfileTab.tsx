import * as React from "react";
import { authApi } from "../../api/auth";
import { getErrorMessage } from "../../api/getErrorMessage";
import { useAuth } from "../../context/useAuth";
import { Button } from "../../components/ui/Button";
import { Input } from "../../components/ui/Input";
import { Toast } from "../../components/ui/Toast";

export const ProfileTab: React.FC = () => {
  const { user, logout } = useAuth();
  const [currentPassword, setCurrentPassword] = React.useState("");
  const [newPassword, setNewPassword] = React.useState("");
  const [confirmPassword, setConfirmPassword] = React.useState("");
  const [error, setError] = React.useState<string | null>(null);
  const [submitting, setSubmitting] = React.useState(false);
  const [toast, setToast] = React.useState<{
    message: string;
    type: "error" | "success";
  } | null>(null);

  const handleChangePassword = async (event: React.FormEvent) => {
    event.preventDefault();
    setError(null);
    if (newPassword.length < 10) {
      setError("Password must be at least 10 characters.");
      return;
    }
    if (newPassword !== confirmPassword) {
      setError("New passwords do not match.");
      return;
    }
    setSubmitting(true);
    try {
      await authApi.changePassword({ currentPassword, newPassword });
      setToast({
        message: "Password changed. Please sign in again.",
        type: "success",
      });
      await logout();
    } catch (changeError: unknown) {
      setToast({ message: getErrorMessage(changeError), type: "error" });
      setSubmitting(false);
    }
  };

  const handleLogoutAll = async () => {
    if (!window.confirm("Log out of all devices? Other sessions will need to sign in again.")) {
      return;
    }
    try {
      await authApi.logoutAll();
    } catch (logoutError: unknown) {
      setToast({ message: getErrorMessage(logoutError), type: "error" });
      return;
    }
    await logout();
  };

  return (
    <div className="mx-auto w-full max-w-xl space-y-6">
      <section className="rounded-xl border border-border bg-surface p-5 shadow-card">
        <h2 className="text-base font-semibold text-brand">Profile</h2>
        <p className="mt-1 text-sm text-muted">
          {user ? `${user.name} · ${user.email}` : "Signed in"}
        </p>
      </section>

      <form
        onSubmit={handleChangePassword}
        className="space-y-4 rounded-xl border border-border bg-surface p-5 shadow-card"
      >
        <h2 className="text-base font-semibold text-brand">Change password</h2>
        <Input
          id="current-password"
          label="Current password"
          type="password"
          value={currentPassword}
          onChange={(event) => setCurrentPassword(event.target.value)}
          autoComplete="current-password"
        />
        <Input
          id="new-password"
          label="New password"
          type="password"
          value={newPassword}
          onChange={(event) => setNewPassword(event.target.value)}
          autoComplete="new-password"
          error={error ?? undefined}
        />
        <Input
          id="confirm-password"
          label="Confirm new password"
          type="password"
          value={confirmPassword}
          onChange={(event) => setConfirmPassword(event.target.value)}
          autoComplete="new-password"
        />
        <p className="text-xs text-muted">
          Changing your password signs out every session, including this one.
        </p>
        <Button type="submit" disabled={submitting}>
          {submitting ? "Changing…" : "Change password"}
        </Button>
      </form>

      <section className="rounded-xl border border-border bg-surface p-5 shadow-card">
        <h2 className="text-base font-semibold text-brand">Sessions</h2>
        <p className="mt-1 text-sm text-muted">
          Revoke refresh tokens on every device and sign in again everywhere.
        </p>
        <div className="mt-4">
          <Button type="button" variant="outline" onClick={handleLogoutAll}>
            Log out of all devices
          </Button>
        </div>
      </section>

      {toast && (
        <Toast
          message={toast.message}
          type={toast.type}
          onClose={() => setToast(null)}
        />
      )}
    </div>
  );
};
