const MINUTE = 60;
const HOUR = MINUTE * 60;
const DAY = HOUR * 24;

/** Compact relative time for recent timestamps, falling back to a plain date further back. */
export function formatRelativeTime(iso: string): string {
  const date = new Date(iso);
  const seconds = Math.floor((Date.now() - date.getTime()) / 1000);

  if (Number.isNaN(seconds)) {
    return "";
  }
  if (seconds < 45) {
    return "Just now";
  }
  if (seconds < HOUR) {
    return `${Math.floor(seconds / MINUTE)}m ago`;
  }
  if (seconds < DAY) {
    return `${Math.floor(seconds / HOUR)}h ago`;
  }
  if (seconds < DAY * 7) {
    return `${Math.floor(seconds / DAY)}d ago`;
  }
  return date.toLocaleDateString(undefined, { month: "short", day: "numeric" });
}
