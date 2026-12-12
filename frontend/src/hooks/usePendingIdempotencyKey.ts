import * as React from "react";

interface PendingSubmission {
  fingerprint: string;
  key: string;
}

export const usePendingIdempotencyKey = () => {
  const pendingSubmission = React.useRef<PendingSubmission | null>(null);

  const keyFor = React.useCallback((request: object): string => {
    const fingerprint = JSON.stringify(request);
    if (pendingSubmission.current?.fingerprint !== fingerprint) {
      pendingSubmission.current = {
        fingerprint,
        key: crypto.randomUUID(),
      };
    }
    return pendingSubmission.current.key;
  }, []);

  const clear = React.useCallback(() => {
    pendingSubmission.current = null;
  }, []);

  return { keyFor, clear };
};
