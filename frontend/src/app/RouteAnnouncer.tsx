import { useEffect, useRef, useState } from "react";
import { useLocation } from "react-router-dom";
import { useTranslation } from "react-i18next";

export function RouteAnnouncer() {
  const { pathname } = useLocation();
  const { t, i18n } = useTranslation();
  const previousPath = useRef<string | null>(null);
  const [announcement, setAnnouncement] = useState("");

  useEffect(() => {
    const isNavigation =
      previousPath.current !== null && previousPath.current !== pathname;
    previousPath.current = pathname;

    const frame = window.requestAnimationFrame(() => {
      const main = document.getElementById("main-content");
      const heading = main?.querySelector("h1") ?? document.querySelector("h1");
      const titleText = heading?.textContent?.trim();
      document.title = titleText
        ? t("app.titleWithPage", { title: titleText })
        : t("app.defaultTitle");

      if (isNavigation) {
        setAnnouncement(
          t("app.navigatedTo", { title: titleText || t("app.name") }),
        );
        const target = heading ?? main;
        if (target instanceof HTMLElement) {
          if (!target.hasAttribute("tabindex")) {
            target.setAttribute("tabindex", "-1");
          }
          target.focus({ preventScroll: true });
        }
      }
    });

    return () => window.cancelAnimationFrame(frame);
  }, [pathname, i18n.language, t]);

  return (
    <div
      className="sr-only"
      role="status"
      aria-live="polite"
      aria-atomic="true"
    >
      {announcement}
    </div>
  );
}
