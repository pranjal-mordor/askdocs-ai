import { deleteRequest, getJson, postMultipart } from "./httpClient";
import type { DocumentResponse, UploadDocumentResponse } from "../types/api";

export function uploadDocument(file: File): Promise<UploadDocumentResponse> {
  const formData = new FormData();
  formData.append("file", file);
  return postMultipart<UploadDocumentResponse>("/api/documents", formData);
}

export function listDocuments(): Promise<DocumentResponse[]> {
  return getJson<DocumentResponse[]>("/api/documents");
}

export function getDocument(documentId: string): Promise<DocumentResponse> {
  return getJson<DocumentResponse>(`/api/documents/${documentId}`);
}

export function deleteDocument(documentId: string): Promise<void> {
  return deleteRequest<void>(`/api/documents/${documentId}`);
}
