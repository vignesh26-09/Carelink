import i18n from "i18next";
import { initReactI18next } from "react-i18next";
import en from "./en.json";
import ta from "./ta.json";

export const supportedLanguages = ["en", "ta"] as const;
export type SupportedLanguage = (typeof supportedLanguages)[number];

const storageKey = "carelink-language";

function readInitialLanguage(): SupportedLanguage {
  if (typeof window === "undefined") return "en";
  try {
    const stored = window.localStorage.getItem(storageKey);
    if (stored === "en" || stored === "ta") return stored;
  } catch {
    // Ignore storage access failures in restricted environments.
  }
  return "en";
}

function applyDocumentLanguage(language: string) {
  if (typeof document === "undefined") return;
  document.documentElement.lang = language === "ta" ? "ta" : "en";
}

const initialLanguage = readInitialLanguage();

void i18n.use(initReactI18next).init({
  lng: initialLanguage,
  fallbackLng: "en",
  supportedLngs: [...supportedLanguages],
  resources: {
    en: { translation: en },
    ta: { translation: ta },
  },
  interpolation: { escapeValue: false },
});

applyDocumentLanguage(initialLanguage);

i18n.on("languageChanged", (language) => {
  applyDocumentLanguage(language);
  try {
    window.localStorage.setItem(storageKey, language);
  } catch {
    // Ignore storage write errors.
  }
});

export function changeLanguage(language: SupportedLanguage) {
  return i18n.changeLanguage(language);
}

export default i18n;
