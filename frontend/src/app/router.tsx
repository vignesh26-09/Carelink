import { useTranslation } from "react-i18next";
import type { ReactNode } from "react";
import {
  createBrowserRouter,
  useRouteError,
  useOutletContext,
} from "react-router-dom";
import { errorMessage } from "../lib/types";
export type Screen =
  | "home"
  | "login"
  | "password-login"
  | "register"
  | "register-doctor"
  | "verify-email"
  | "password-reset"
  | "mfa"
  | "recovery-codes"
  | "hospitals"
  | "doctors"
  | "doctor-detail"
  | "hospital-detail"
  | "terms"
  | "privacy"
  | "booking"
  | "doctor-approval"
  | "workspace"
  | "not-found";
export const routePaths: Record<Screen, string> = {
  home: "/",
  login: "/signin",
  "password-login": "/signin/password",
  register: "/register",
  "register-doctor": "/doctor/apply",
  "verify-email": "/verify-email",
  "password-reset": "/forgot-password",
  mfa: "/mfa",
  "recovery-codes": "/recovery-codes",
  hospitals: "/hospitals",
  doctors: "/doctors",
  "doctor-detail": "/doctors/:doctorId",
  "hospital-detail": "/hospitals/:hospitalId",
  terms: "/terms",
  privacy: "/privacy",
  booking: "/book/:doctorId",
  "doctor-approval": "/doctor/approval",
  workspace: "/workspace/:tab",
  "not-found": "/not-found",
};
function RouteError() {
  const { t } = useTranslation();
  const error = useRouteError();
  return (
    <main id="main-content" tabIndex={-1} className="page" role="alert">
      <h1>{t("app.routeError")}</h1>
      <p>{errorMessage(error)}</p>
      <a href="/">{t("app.home")}</a>
    </main>
  );
}
function RouteLoading() {
  const { t } = useTranslation();
  return (
    <main id="main-content" tabIndex={-1} className="page" aria-busy="true">
      <div className="ui-skeleton" role="status" aria-label={t("ui.loading")}>
        <span aria-hidden="true" />
        <span aria-hidden="true" />
        <span aria-hidden="true" />
      </div>
    </main>
  );
}
function RouteOutlet() {
  return useOutletContext<ReactNode>();
}
export const router = createBrowserRouter([
  ...(import.meta.env.DEV
    ? [
        {
          path: "/design",
          lazy: async () => ({
            Component: (await import("./DesignPage")).default,
          }),
          errorElement: <RouteError />,
          hydrateFallbackElement: <RouteLoading />,
        },
      ]
    : []),
  {
    path: "/",
    lazy: async () => ({ Component: (await import("./App")).default }),
    errorElement: <RouteError />,
    hydrateFallbackElement: <RouteLoading />,
    children: [
      {
        index: true,
        element: <RouteOutlet />,
        errorElement: <RouteError />,
        handle: { screen: "home" },
      },
      ...Object.entries(routePaths)
        .filter(([screen]) => screen !== "home" && screen !== "not-found")
        .map(([screen, path]) => ({
          path: path.slice(1),
          element: <RouteOutlet />,
          errorElement: <RouteError />,
          handle: { screen },
        })),
      {
        path: "workspace/:tab/:itemId",
        element: <RouteOutlet />,
        errorElement: <RouteError />,
        handle: { screen: "workspace" },
      },
      {
        path: "workspace",
        element: <RouteOutlet />,
        errorElement: <RouteError />,
        handle: { screen: "workspace" },
      },
      {
        path: "*",
        element: <RouteOutlet />,
        errorElement: <RouteError />,
        handle: { screen: "not-found" },
      },
    ],
  },
]);
