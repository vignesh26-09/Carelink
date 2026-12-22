import i18n from "../i18n";

export function intlLocale(language = i18n.language): string {
  return language === "ta" ? "ta-IN" : "en-IN";
}

export function formatCurrency(
  amount?: number | string | null,
  currency = "INR",
  language?: string,
): string {
  return new Intl.NumberFormat(intlLocale(language), {
    style: "currency",
    currency,
  }).format(Number(amount || 0));
}

export function formatNumber(
  value?: number | string | null,
  language?: string,
): string {
  return new Intl.NumberFormat(intlLocale(language)).format(Number(value || 0));
}

export function formatDateTime(
  value?: string | Date | null,
  options: Intl.DateTimeFormatOptions = {
    dateStyle: "medium",
    timeStyle: "short",
  },
  language?: string,
): string {
  if (!value) return "—";
  return new Intl.DateTimeFormat(intlLocale(language), options).format(
    value instanceof Date ? value : new Date(value),
  );
}

export function formatDate(
  value?: string | Date | null,
  options: Intl.DateTimeFormatOptions = { dateStyle: "medium" },
  language?: string,
): string {
  return formatDateTime(value, options, language);
}

export function formatTime(
  value?: string | Date | null,
  options: Intl.DateTimeFormatOptions = {
    hour: "numeric",
    minute: "2-digit",
  },
  language?: string,
): string {
  return formatDateTime(value, options, language);
}
