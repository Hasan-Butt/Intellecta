import { StrictMode } from "react";
import { render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import ClassroomCallback from "./ClassroomCallback";
import api from "../../services/api";
import { httpError, mockApi } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const open = (query) =>
  render(
    <StrictMode>
      <MemoryRouter initialEntries={[`/classroom/callback${query}`]}>
        <Routes>
          <Route path="/classroom/callback" element={<ClassroomCallback />} />
          <Route path="/settings" element={<p>Settings page</p>} />
        </Routes>
      </MemoryRouter>
    </StrictMode>
  );

const callsTo = (url) => api.post.mock.calls.filter((call) => call[0] === url);

test("connects once, imports, then returns to settings", async () => {
  mockApi(api, { "POST /classroom/callback": {}, "POST /classroom/sync": {} });
  open("?code=abc&state=7.1.sig&scope=x");

  expect(await screen.findByText("Settings page")).toBeInTheDocument();
  expect(callsTo("/classroom/callback")).toEqual([["/classroom/callback", { code: "abc", state: "7.1.sig" }]]);
  expect(callsTo("/classroom/sync")).toHaveLength(1);
});

test("explains when the student pressed Cancel at Google", async () => {
  mockApi(api);
  open("?error=access_denied&state=7.1.sig");
  expect(await screen.findByRole("alert")).toHaveTextContent("nothing was connected");
  expect(api.post).not.toHaveBeenCalled();
});

test("shows why the connection failed", async () => {
  mockApi(api, { "POST /classroom/callback": httpError(400, { message: "This connection request has expired." }) });
  open("?code=abc&state=old");
  expect(await screen.findByRole("alert")).toHaveTextContent("This connection request has expired.");
  expect(callsTo("/classroom/sync")).toHaveLength(0);
});

test("says the account is connected when only the first import fails", async () => {
  mockApi(api, { "POST /classroom/callback": {}, "POST /classroom/sync": httpError(502) });
  open("?code=abc&state=7.1.sig");
  expect(await screen.findByRole("alert")).toHaveTextContent("is connected, but the first import failed");
});
