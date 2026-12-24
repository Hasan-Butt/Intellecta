import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import Swal from "sweetalert2";
import RewardsPage from "./RewardsPage";
import api from "../../services/api";
import { httpError, logInAs, mockApi, renderPage } from "../../test-utils/renderPage";
import { uploadFile } from "../../utils/uploadthing";

jest.mock("../../services/api");
jest.mock("../../utils/uploadthing");
jest.mock("sweetalert2", () => ({ fire: jest.fn() })); // the real module injects a stylesheet that slows every role query

const { alert } = window;

const badge = (badgeKey, displayName, rarity, extra = {}) => ({
  badgeKey, displayName, rarity, description: `${displayName} badge`, targetPercentage: 10, unlockPercentage: 20, unlockCount: 3,
  ruleType: "TOTAL_SESSIONS", ruleThreshold: 5, systemDefined: false, ...extra,
});

const badges = [
  badge("LEGEND", "Legend", "LEGENDARY", { unlockPercentage: 5 }),
  badge("STARTER", "Starter", "COMMON", { unlockPercentage: 60, systemDefined: true }),
  badge("REGULAR", "Regular", "RARE", { unlockPercentage: 25 }),
  badge("CASUAL", "Casual", "COMMON", { unlockPercentage: 30 }),
];

const routes = (overrides = {}) => ({ "GET /admin/badges": badges, ...overrides });

// The edit window's only unnamed buttons are Close and, for custom badges, Delete.
const unnamedButtons = () => screen.getAllByRole("button", { name: "" });
const edit = async (name) => userEvent.click(await screen.findByRole("heading", { name }));

beforeEach(() => {
  logInAs("ADMIN");
  Swal.fire.mockResolvedValue({ isConfirmed: true });
  window.alert = jest.fn();
});

afterEach(() => { window.alert = alert; });

test("groups the badges by rarity and sums them up", async () => {
  mockApi(api, routes());
  renderPage(<RewardsPage />);

  expect(await screen.findByRole("heading", { name: "30.0% Unlock Rate" })).toBeInTheDocument();
  expect(screen.getByText("5% Earned")).toBeInTheDocument(); // only top tiers show this
  expect(screen.getByText("Displaying 3 of 4")).toBeInTheDocument();
  expect(screen.getByText("50% ACTIVE")).toBeInTheDocument(); // common: 2 of 4
  expect(screen.getAllByText("25% ACTIVE")).toHaveLength(2); // rare and legendary
  expect(screen.getByText("0% ACTIVE")).toBeInTheDocument(); // epic
});

test("editing saves the changed fields and reloads", async () => {
  let list = badges;
  mockApi(api, routes({
    "GET /admin/badges": () => list,
    "PUT /admin/badges/REGULAR": (body) => { list = [{ ...badges[2], ...body }]; return {}; },
  }));
  renderPage(<RewardsPage />);
  await edit("Regular");
  expect(screen.getByText("Configuration for REGULAR")).toBeInTheDocument();

  userEvent.type(screen.getByDisplayValue("Regular"), "{selectall}Devoted");
  userEvent.selectOptions(screen.getAllByRole("combobox")[0], "EPIC");
  userEvent.click(screen.getByRole("button", { name: "Save Configuration" }));

  expect(await screen.findByRole("heading", { name: "Devoted" })).toBeInTheDocument();
  expect(api.put).toHaveBeenCalledWith("/admin/badges/REGULAR", {
    displayName: "Devoted", description: "Regular badge", rarity: "EPIC", targetPercentage: 10, ruleType: "TOTAL_SESSIONS", ruleThreshold: 5,
  });
});

test("a failed save warns and keeps the editor open", async () => {
  mockApi(api, routes({ "PUT /admin/badges/REGULAR": httpError(500) }));
  renderPage(<RewardsPage />);
  await edit("Regular");

  userEvent.click(screen.getByRole("button", { name: "Save Configuration" }));

  await waitFor(() => expect(window.alert).toHaveBeenCalledWith("Failed to save badge"));
  expect(screen.getByText("Configuration for REGULAR")).toBeInTheDocument();
});

test("creates a badge with a normalised key and its picture", async () => {
  uploadFile.mockResolvedValue("https://cdn.test/owl.png");
  let list = badges;
  mockApi(api, routes({
    "GET /admin/badges": () => list,
    "POST /admin/badges": (body) => { list = [...badges, badge(body.badgeKey, body.displayName, body.rarity)]; return {}; },
    "POST /admin/badges/NIGHT_OWL/image": {},
  }));
  renderPage(<RewardsPage />);
  userEvent.click(await screen.findByRole("button", { name: "Create New Reward" }));
  userEvent.paste(screen.getByPlaceholderText("e.g. NIGHT_OWL"), "night owl");
  userEvent.paste(screen.getByPlaceholderText("e.g. Night Owl"), "Night Owl");
  const picture = new File(["x"], "owl.png", { type: "image/png" });
  userEvent.upload(screen.getByLabelText("Upload Asset"), picture);
  expect(await screen.findByRole("img", { name: "Preview" })).toBeInTheDocument();

  userEvent.click(screen.getByRole("button", { name: "Create Badge" }));

  expect(await screen.findByRole("heading", { name: "Night Owl" })).toBeInTheDocument();
  expect(api.post).toHaveBeenCalledWith("/admin/badges", {
    badgeKey: "NIGHT_OWL", displayName: "Night Owl", description: "", rarity: "COMMON", ruleType: "TOTAL_SESSIONS", ruleThreshold: 1, targetPercentage: 0,
  });
  expect(uploadFile).toHaveBeenCalledWith(picture);
  expect(api.post).toHaveBeenCalledWith("/admin/badges/NIGHT_OWL/image", { imageUrl: "https://cdn.test/owl.png" });
});

test("a badge without a name or with a taken key is refused with a reason", async () => {
  mockApi(api, routes({ "POST /admin/badges": httpError(409, { message: "Key already exists" }) }));
  renderPage(<RewardsPage />);
  userEvent.click(await screen.findByRole("button", { name: "Create New Reward" }));
  userEvent.paste(screen.getByPlaceholderText("e.g. NIGHT_OWL"), "regular");

  userEvent.click(screen.getByRole("button", { name: "Create Badge" }));
  expect(screen.getByText("Badge Key and Display Name are required.")).toBeInTheDocument();
  expect(api.post).not.toHaveBeenCalled();

  userEvent.paste(screen.getByPlaceholderText("e.g. Night Owl"), "Regular");
  userEvent.click(screen.getByRole("button", { name: "Create Badge" }));
  expect(await screen.findByText("Key already exists")).toBeInTheDocument();
  expect(screen.getByPlaceholderText("e.g. NIGHT_OWL")).toHaveValue("REGULAR");
});

test("deletes a custom badge after confirmation", async () => {
  let list = badges;
  mockApi(api, routes({
    "GET /admin/badges": () => list,
    "DELETE /admin/badges/REGULAR": () => { list = badges.filter((b) => b.badgeKey !== "REGULAR"); return {}; },
  }));
  renderPage(<RewardsPage />);
  await edit("Regular");

  Swal.fire.mockResolvedValueOnce({ isConfirmed: false });
  userEvent.click(unnamedButtons()[1]);
  await waitFor(() => expect(Swal.fire).toHaveBeenCalledTimes(1));
  expect(api.delete).not.toHaveBeenCalled();

  userEvent.click(unnamedButtons()[1]);
  expect(await screen.findByText("Displaying 2 of 3")).toBeInTheDocument();
  expect(screen.queryByRole("heading", { name: "Regular" })).not.toBeInTheDocument();
});

test("a built-in badge cannot be deleted", async () => {
  mockApi(api, routes());
  renderPage(<RewardsPage />);
  await edit("Starter");

  expect(unnamedButtons()).toHaveLength(1);
});

test.each([["no badges", []], ["a failed load", httpError(500)]])("offers to create the first badge after %s", async (_case, answer) => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  mockApi(api, routes({ "GET /admin/badges": answer }));
  renderPage(<RewardsPage />);

  expect(await screen.findByRole("heading", { name: "0.0% Unlock Rate" })).toBeInTheDocument();
  userEvent.click(screen.getByText("Add Badge"));

  expect(screen.getByRole("heading", { name: "Create New Badge" })).toBeInTheDocument();
});
