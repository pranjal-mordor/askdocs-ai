import { getJson } from "./httpClient";
import type { HealthResponse } from "../types/api";

export function checkHealth(): Promise<HealthResponse> {
  return getJson<HealthResponse>("/api/health");
}
