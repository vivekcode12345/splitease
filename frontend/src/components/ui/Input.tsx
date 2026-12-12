import * as React from "react";

interface InputProps extends React.InputHTMLAttributes<HTMLInputElement> {
  label?: string;
  error?: string;
}

const Input = React.forwardRef<HTMLInputElement, InputProps>(
  ({ className, label, error, id, ...props }, ref) => {
    return (
      <div className="mb-4">
        {label && (
          <label htmlFor={id} className="mb-1 block text-sm font-medium text-muted">
            {label}
          </label>
        )}
        <input
          id={id}
          className={`h-10 w-full rounded-md border border-border bg-surface px-3 py-2 text-sm text-brand placeholder-slate-400 transition-colors focus:border-brand focus:outline-none focus:ring-2 focus:ring-brand/20 ${error ? "border-negative focus:border-negative focus:ring-negative/20" : ""} ${className || ""}`}
          ref={ref}
          {...props}
        />
        {error && <p className="mt-1 text-xs text-negative">{error}</p>}
      </div>
    );
  },
);

Input.displayName = "Input";

export { Input };
