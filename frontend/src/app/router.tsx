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
  booking: "/book/:doctorId",
  "doctor-approval": "/doctor/approval",
  workspace: "/workspace/:tab",
  "not-found": "/not-found",
};
function RouteError() {
  const error = useRouteError();
  return (
    <main className="page" role="alert">
      <h1>Unable to open this page</h1>
      <p>{errorMessage(error)}</p>
      <a href="/">Return to CareLink</a>
    </main>
  );
}
function RouteOutlet() {
  return useOutletContext<ReactNode>();
}
export const router = createBrowserRouter([
  {
    path: "/",
    lazy: async () => ({ Component: (await import("./App")).default }),
    errorElement: <RouteError />,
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
