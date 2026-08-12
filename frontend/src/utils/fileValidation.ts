const ALLOWED_EXTENSIONS = ["pdf", "docx", "txt", "md"];
const MAX_FILE_SIZE_BYTES = 25 * 1024 * 1024;

/** Fast client-side check only. The backend remains the authoritative validator. */
export function validateFile(file: File): string | null {
  const extension = file.name.split(".").pop()?.toLowerCase();
  if (!extension || !ALLOWED_EXTENSIONS.includes(extension)) {
    return "Unsupported file type. Use PDF, DOCX, TXT, or MD.";
  }
  if (file.size > MAX_FILE_SIZE_BYTES) {
    return "File is too large. Maximum size is 25 MB.";
  }
  return null;
}
