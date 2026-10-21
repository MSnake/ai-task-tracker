import { createContext, useCallback, useContext, useState } from 'react';
import type { ReactNode } from 'react';

type Notify = (message: string) => void;

const ToastContext = createContext<Notify>(() => undefined);

export const useToast = () => useContext(ToastContext);

/** Провайдер всплывающих сообщений об ошибках. */
export function ToastProvider({ children }: { children: ReactNode }) {
  const [message, setMessage] = useState<string | null>(null);

  const notify = useCallback((text: string) => {
    setMessage(text);
    window.setTimeout(() => setMessage((current) => (current === text ? null : current)), 5000);
  }, []);

  return (
    <ToastContext.Provider value={notify}>
      {children}
      {message && (
        <div className="toast" role="alert">
          {message}
        </div>
      )}
    </ToastContext.Provider>
  );
}
