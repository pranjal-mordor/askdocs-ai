import { postJson } from "./httpClient";
import type { ChatRequest, ChatResponse } from "../types/api";

export function askQuestion(documentId: string, question: string): Promise<ChatResponse> {
  const body: ChatRequest = { question };
  return postJson<ChatResponse>(`/api/documents/${documentId}/chat`, body);
}
