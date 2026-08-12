import type { ErrorResponse } from "../types/api";

// Single source of truth for the backend origin. No component or other service may read
// import.meta.env or hardcode a host - everything goes through this module.
const BASE_URL = import.meta.env.VITE_API_BASE_URL ?? "http://localhost:8080";

/** Thrown when the backend returned an HTTP error response (parsed from the standard ErrorResponse body when possible). */
export class ApiError extends Error {
  readonly status: number;
  readonly errorResponse: ErrorResponse | null;

  constructor(status: number, errorResponse: ErrorResponse | null) {
    super(errorResponse?.message ?? `Request failed with status ${status}.`);
    this.name = "ApiError";
    this.status = status;
    this.errorResponse = errorResponse;
  }
}

/** Thrown when the request never reached the server (offline, DNS failure, CORS block, etc.). */
export class NetworkError extends Error {
  readonly cause: unknown;

  constructor(cause: unknown) {
    super("Unable to reach the server.");
    this.name = "NetworkError";
    this.cause = cause;
  }
}

async function parseErrorResponse(response: Response): Promise<ErrorResponse | null> {
  try {
    return (await response.json()) as ErrorResponse;
  } catch {
    return null;
  }
}

async function handleResponse<T>(response: Response): Promise<T> {
  if (response.status === 204) {
    return undefined as T;
  }

  if (!response.ok) {
    throw new ApiError(response.status, await parseErrorResponse(response));
  }

  return (await response.json()) as T;
}

async function request<T>(path: string, init: RequestInit): Promise<T> {
  let response: Response;
  try {
    response = await fetch(`${BASE_URL}${path}`, init);
  } catch (cause) {
    throw new NetworkError(cause);
  }
  return handleResponse<T>(response);
}

export function getJson<T>(path: string): Promise<T> {
  return request<T>(path, { method: "GET" });
}

export function postJson<T>(path: string, body: unknown): Promise<T> {
  return request<T>(path, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}

/** For multipart bodies, Content-Type must NOT be set manually - the browser computes the boundary. */
export function postMultipart<T>(path: string, formData: FormData): Promise<T> {
  return request<T>(path, {
    method: "POST",
    body: formData,
  });
}

export function deleteRequest<T>(path: string): Promise<T> {
  return request<T>(path, { method: "DELETE" });
}
