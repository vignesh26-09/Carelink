import { useTranslation } from "react-i18next";
import {
  changeLanguage,
  supportedLanguages,
  type SupportedLanguage,
} from "./index";

export function LanguageSwitcher({ className = "" }: { className?: string }) {
  const { t, i18n } = useTranslation();
  const current: SupportedLanguage = i18n.language === "ta" ? "ta" : "en";
  return (
    <label className={`ui-lang-switcher ${className}`}>
      <span className="sr-only">{t("lang.label")}</span>
      <select
        value={current}
        aria-label={t("lang.switch", { language: t(`lang.${current}`) })}
        onChange={(event) => {
          const next = event.target.value;
          if (next === "en" || next === "ta") void changeLanguage(next);
        }}
      >
        {supportedLanguages.map((code) => (
          <option key={code} value={code} lang={code}>
            {t(`lang.${code}`)}
          </option>
        ))}
      </select>
    </label>
  );
}
