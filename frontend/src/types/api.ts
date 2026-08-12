// Mirrors the actual backend JSON contracts exactly (see backend com.askdocs.document.dto,
// com.askdocs.health.controller, and com.askdocs.exception.ErrorResponse). Field names are not
// guessed - they match the real Java records, including the two known-different id field names
// between UploadDocumentResponse ("documentId") and DocumentResponse ("id").

export type DocumentStatus = "UPLOADING" | "PROCESSING" | "READY" | "FAILED";

/** POST /api/documents response. */
export interface UploadDocumentResponse {
  documentId: string;
  status: DocumentStatus;
}

/** GET /api/documents and GET /api/documents/{id} response. */
export interface DocumentResponse {
  id: string;
  originalFilename: string;
  contentType: string;
  fileSize: number;
  pageCount: number | null;
  status: DocumentStatus;
  uploadedAt: string;
  updatedAt: string;
}

/** POST /api/documents/{id}/chat request body. */
export interface ChatRequest {
  question: string;
}

/** A single entry in ChatResponse.citations. page is null for non-paginated formats (TXT/DOCX/Markdown). */
export interface CitationResponse {
  page: number | null;
  chunk: number | null;
}

/** POST /api/documents/{id}/chat response. */
export interface ChatResponse {
  answer: string;
  citations: CitationResponse[];
}

/** GET /api/health response. */
export interface HealthResponse {
  status: string;
}

/** Shape returned by GlobalExceptionHandler for every 4xx/5xx response. */
export interface ErrorResponse {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  path: string;
}
