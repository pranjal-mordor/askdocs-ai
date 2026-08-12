import { useEffect, useState } from "react";
import { checkHealth } from "../services/healthService";

export type BackendHealthStatus = "checking" | "up" | "unavailable";

export function useBackendHealth(): BackendHealthStatus {
  const [status, setStatus] = useState<BackendHealthStatus>("checking");

  useEffect(() => {
    let cancelled = false;

    checkHealth()
      .then(() => {
        if (!cancelled) {
          setStatus("up");
        }
      })
      .catch(() => {
        if (!cancelled) {
          setStatus("unavailable");
        }
      });

    return () => {
      cancelled = true;
    };
  }, []);

  return status;
}
