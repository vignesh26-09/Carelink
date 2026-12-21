import {
  createContext,
  useContext,
  useEffect,
  useState,
  type ReactNode,
} from "react";
import { useTranslation } from "react-i18next";
import { IconButton } from "../components/ui/Controls";
type Preference = "system" | "light" | "dark";
const key = "carelink-theme";
const ThemeContext = createContext<{
  preference: Preference;
  setPreference: (value: Preference) => void;
} | null>(null);
function storedPreference(): Preference {
  const value = localStorage.getItem(key);
  return value === "light" || value === "dark" ? value : "system";
}
export function ThemeProvider({ children }: { children: ReactNode }) {
  const [preference, setPreference] = useState<Preference>(storedPreference);
  useEffect(() => {
    const query = window.matchMedia("(prefers-color-scheme: dark)");
    function apply() {
      document.documentElement.dataset.theme =
        preference === "system"
          ? query.matches
            ? "dark"
            : "light"
          : preference;
    }
    apply();
    query.addEventListener("change", apply);
    localStorage.setItem(key, preference);
    return () => query.removeEventListener("change", apply);
  }, [preference]);
  return (
    <ThemeContext.Provider value={{ preference, setPreference }}>
      {children}
    </ThemeContext.Provider>
  );
}
export function ThemeToggle() {
  const { t } = useTranslation();
  const theme = useContext(ThemeContext);
  if (!theme) return null;
  const next =
    theme.preference === "system"
      ? "light"
      : theme.preference === "light"
        ? "dark"
        : "system";
  return (
    <IconButton
      label={t("theme.switch", { mode: t(`theme.${next}`) })}
      title={t(`theme.${theme.preference}`)}
      onClick={() => theme.setPreference(next)}
    >
      {theme.preference === "dark"
        ? "\u263e"
        : theme.preference === "light"
          ? "\u2600"
          : "\u25d0"}
    </IconButton>
  );
}
