import * as React from "react";

interface ModalProps {
  isOpen: boolean;
  onClose: () => void;
  title: string;
  children: React.ReactNode;
}

const Modal: React.FC<ModalProps> = ({ isOpen, onClose, title, children }) => {
  if (!isOpen) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center">
      <div
        className="fixed inset-0 bg-brand/40 backdrop-blur-xs"
        onClick={onClose}
      />
      <div className="relative w-full max-w-md mx-4">
        <div className="max-h-[90vh] overflow-y-auto rounded-2xl border border-border bg-surface p-6 shadow-card">
          <div className="flex items-center justify-between mb-4">
            <h3 className="text-lg font-semibold text-brand">{title}</h3>
            <button
              onClick={onClose}
              aria-label="Close dialog"
              className="text-muted transition-colors hover:text-brand"
            >
              ✕
            </button>
          </div>
          {children}
        </div>
      </div>
    </div>
  );
};

export { Modal };
