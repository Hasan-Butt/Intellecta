import api from "../services/api";
import { browserTimeZone, reportTimeZone } from "./timeZone";

jest.mock("../services/api");

beforeEach(() => api.put.mockResolvedValue({}));

test.each([null, "Antarctica/Troll"])("tells the server when it knows %p", async (known) => {
  await reportTimeZone(7, known);

  expect(api.put).toHaveBeenCalledWith("/users/7/profile", { timeZone: browserTimeZone() });
});

test("stays quiet when the server is right or does not know about time zones yet", async () => {
  await reportTimeZone(7, browserTimeZone());
  await reportTimeZone(7, undefined);

  expect(api.put).not.toHaveBeenCalled();
});

test("a failed report does not get in the way", async () => {
  jest.spyOn(console, "error").mockImplementation(() => {});
  api.put.mockRejectedValue(new Error("offline"));

  await expect(reportTimeZone(7, null)).resolves.toBeUndefined();
});
