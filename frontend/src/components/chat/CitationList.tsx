import type { CitationResponse } from "../../types/api";

interface CitationListProps {
  citations: CitationResponse[];
}

export function CitationList({ citations }: CitationListProps) {
  const labels = uniqueCitationLabels(citations);
  if (labels.length === 0) {
    return null;
  }

  return (
    <div className="mt-3 border-t border-slate-100 pt-3">
      <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Sources</p>
      <ul className="mt-1.5 flex flex-wrap gap-1.5">
        {labels.map((label) => (
          <li
            key={label}
            className="rounded-md border border-slate-200 bg-slate-50 px-2 py-1 text-xs font-medium text-slate-600"
          >
            {label}
          </li>
        ))}
      </ul>
    </div>
  );
}

/**
 * chunkIndex is retrieval's internal addressing scheme, not something a user can act on - a page
 * number lets someone actually go find the passage in the source document, so that's the only
 * location detail surfaced here. Multiple retrieved chunks can share a page (or, for non-paginated
 * formats, all lack one), so labels are deduplicated rather than listed one-per-chunk.
 */
function uniqueCitationLabels(citations: CitationResponse[]): string[] {
  const pages = new Set<number>();
  let hasNonPaginated = false;

  for (const citation of citations) {
    if (citation.page !== null) {
      pages.add(citation.page);
    } else {
      hasNonPaginated = true;
    }
  }

  const labels = Array.from(pages)
    .sort((a, b) => a - b)
    .map((page) => `Page ${page}`);

  if (hasNonPaginated) {
    labels.push("Document content");
  }

  return labels;
}

export function formatCitation(citation: CitationResponse): string {
  return citation.page !== null ? `Page ${citation.page}` : "Document content";
}
