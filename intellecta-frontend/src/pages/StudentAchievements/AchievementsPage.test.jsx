import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import AchievementsPage from "./AchievementsPage";
import api from "../../services/api";
import { onProgress } from "../../utils/celebrations";
import { logInAs, mockApi, renderPage } from "../../test-utils/renderPage";

jest.mock("../../services/api");

const marathon = {
  badgeKey: "MARATHON",
  displayName: "Marathon Mind",
  description: "Focus for 100 hours",
  rarity: "LEGENDARY",
  earned: true,
  earnedAt: "2026-03-14T12:00:00",
};
const earlyBird = {
  badgeKey: "EARLY_BIRD",
  displayName: "Early Bird",
  description: "Study before 7 AM",
  rarity: "COMMON",
  earned: false,
};
const nightOwl = { ...earlyBird, badgeKey: "NIGHT_OWL", displayName: "Night Owl" };

beforeEach(() => logInAs("STUDENT"));

test("shows the collection, the share unlocked and legendary badges on their own", async () => {
  mockApi(api, { "GET /achievements/user/7/all": [marathon, earlyBird, nightOwl] });
  renderPage(<AchievementsPage />);

  expect(await screen.findByText("Early Bird")).toBeInTheDocument();
  expect(screen.getByText("33%")).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "Legendary Feats" })).toBeInTheDocument();
  // Once under Legendary Feats, once in the full collection.
  expect(screen.getAllByText("Marathon Mind")).toHaveLength(2);
});

test("a legendary badge that is not earned stays out of Legendary Feats", async () => {
  mockApi(api, { "GET /achievements/user/7/all": [{ ...marathon, earned: false }] });
  renderPage(<AchievementsPage />);

  expect(await screen.findByText("Marathon Mind")).toBeInTheDocument();
  expect(screen.queryByText("Legendary Feats")).not.toBeInTheDocument();
  expect(screen.getByText("0%")).toBeInTheDocument();
});

test("opening an earned badge shows when it was earned, and it can be closed", async () => {
  mockApi(api, { "GET /achievements/user/7/all": [{ ...marathon, rarity: "RARE" }] });
  renderPage(<AchievementsPage />);

  userEvent.click(await screen.findByText("Marathon Mind"));
  expect(screen.getByText("Focus for 100 hours")).toBeInTheDocument();
  expect(screen.getByText("March 14, 2026")).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "Close Achievement" }));
  expect(screen.queryByText("March 14, 2026")).not.toBeInTheDocument();
});

test("opening a locked badge shows that it still has to be earned", async () => {
  mockApi(api, { "GET /achievements/user/7/all": [earlyBird] });
  renderPage(<AchievementsPage />);

  userEvent.click(await screen.findByText("Early Bird"));

  expect(screen.getByText("Study before 7 AM")).toBeInTheDocument();
  expect(screen.getByText("Requirement")).toBeInTheDocument();
  expect(screen.queryByText("Earned On")).not.toBeInTheDocument();
});

test("shows zero progress when there are no badges", async () => {
  mockApi(api, { "GET /achievements/user/7/all": [] });
  renderPage(<AchievementsPage />);

  expect(await screen.findByRole("heading", { name: "Hall of Fame" })).toBeInTheDocument();
  expect(screen.getByText("0%")).toBeInTheDocument();
});

test("leaves the loading state when the request fails", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, { "GET /achievements/user/7/all": new Error("offline") });
  renderPage(<AchievementsPage />);

  expect(await screen.findByRole("heading", { name: "Milestone Collection" })).toBeInTheDocument();
  await waitFor(() => expect(console.error).toHaveBeenCalledWith("Failed to fetch achievements", expect.any(Error)));
});

test("a badge awarded while the page loads can be celebrated right away", async () => {
  const announced = jest.fn();
  const stop = onProgress(announced);
  mockApi(api, { "GET /achievements/user/7/all": [marathon] });
  renderPage(<AchievementsPage />);

  await screen.findAllByText("Marathon Mind");
  expect(announced).toHaveBeenCalledTimes(1);
  stop();
});
