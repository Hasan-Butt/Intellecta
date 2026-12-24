import { render } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { ThemeProvider } from "../context/ThemeContext";

export const TEST_USER_ID = "7";

// Requests made by the navbar and sidebar that surround almost every page.
const SHELL_ROUTES = {
  [`GET /users/${TEST_USER_ID}/profile`]: { username: "Sara", email: "sara@example.com", streakDays: 3 },
  [`GET /dashboard/user/${TEST_USER_ID}`]: {},
  "GET /notifications": [],
};

/**
 * Answers calls made through services/api. The test file must first call
 * jest.mock("../../services/api") with its own relative path.
 *
 * Keys are "METHOD /path" without the query string. A value is the response
 * body, a function (body, url) => response body, or an Error to reject with.
 * An unlisted request rejects, so a page calling a wrong URL fails its test.
 */
export function mockApi(api, routes = {}) {
  const table = { ...SHELL_ROUTES, ...routes };
  const answer = (method, takesBody) => (url, bodyOrConfig) => {
    const key = `${method} ${url.split("?")[0]}`;
    if (!(key in table)) return Promise.reject(new Error(`Unmocked request: ${key}`));
    const value = table[key];
    const data = typeof value === "function" ? value(takesBody ? bodyOrConfig : undefined, url) : value;
    return data instanceof Error ? Promise.reject(data) : Promise.resolve({ data });
  };
  api.get.mockImplementation(answer("GET", false));
  api.delete.mockImplementation(answer("DELETE", false));
  api.post.mockImplementation(answer("POST", true));
  api.put.mockImplementation(answer("PUT", true));
  api.patch.mockImplementation(answer("PATCH", true));
}

/** An error shaped like the ones axios raises for a non-2xx response. */
export function httpError(status, data = {}) {
  return Object.assign(new Error(`Request failed with status code ${status}`), { response: { status, data } });
}

export function logInAs(role = "STUDENT", userId = TEST_USER_ID) {
  localStorage.setItem("intellecta_userId", userId);
  localStorage.setItem("intellecta_role", role);
}

/** Renders a page with the same providers App.jsx uses. */
export function renderPage(ui, { route = "/" } = {}) {
  return render(
    <ThemeProvider>
      <MemoryRouter initialEntries={[route]}>{ui}</MemoryRouter>
    </ThemeProvider>
  );
}
