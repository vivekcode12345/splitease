import * as React from "react";

interface ToastProps {
  message: string;
  type: "error" | "success";
  onClose: () => void;
  action?: {
    label: string;
    onClick: () => void;
  };
}

const Toast: React.FC<ToastProps> = ({ message, type, onClose, action }) => {
  const tone =
    type === "error"
      ? "border-negative-border bg-negative-soft text-negative"
      : "border-positive-border bg-positive-soft text-positive";
  const icon =
    type === "error" ? (
      <svg
        className="w-5 h-5"
        fill="none"
        stroke="currentColor"
        viewBox="0 0 24 24"
      >
        <path
          strokeLinecap="round"
          strokeLinejoin="round"
          strokeWidth={2}
          d="M6 18L18 6M6 6l12 12"
        />
      </svg>
    ) : (
      <svg
        className="w-5 h-5"
        fill="none"
        stroke="currentColor"
        viewBox="0 0 24 24"
      >
        <path
          strokeLinecap="round"
          strokeLinejoin="round"
          strokeWidth={2}
          d="M5 13l4 4L19 7"
        />
      </svg>
    );

  return (
    <div className="fixed top-4 right-4 z-50 flex w-full max-w-sm flex-col gap-2">
      <div
        role={type === "error" ? "alert" : "status"}
        className={`flex items-center gap-3 rounded-xl border px-4 py-3 shadow-card ${tone}`}
      >
        {icon}
        <div className="flex-1">
          <h4 className="font-semibold">
            {type === "error" ? "Error" : "Success"}
          </h4>
          <p className="text-sm text-brand">{message}</p>
          {action && (
            <button
              type="button"
              onClick={action.onClick}
              className="mt-2 text-sm font-semibold underline"
            >
              {action.label}
            </button>
          )}
        </div>
        <button
          type="button"
          aria-label="Dismiss notification"
          onClick={onClose}
          className="text-muted transition-colors hover:text-brand"
        >
          ✕
        </button>
      </div>
    </div>
  );
};

export { Toast };
