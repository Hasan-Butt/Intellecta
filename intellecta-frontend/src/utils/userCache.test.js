import { waitFor } from "@testing-library/react";
import api from "../services/api";
import { logInAs, mockApi } from "../test-utils/renderPage";
import {
  getInitialDashboard, getInitialProfile, getUserDashboard, getUserProfile, invalidateUserCache, setUserProfile,
} from "./userCache";

jest.mock("../services/api");

beforeEach(() => invalidateUserCache());

describe.each([
  ["profile", getUserProfile, getInitialProfile, "GET /users/7/profile", "intellecta_profile_7", { username: "Sara" }, { username: "Sana" }],
  ["dashboard", getUserDashboard, getInitialDashboard, "GET /dashboard/user/7", "intellecta_dashboard_7", { level: 2 }, { level: 3 }],
])("%s", (_name, fetchIt, getInitial, route, storageKey, first, second) => {
  test("is fetched once, then served from the cache until a refresh is forced", async () => {
    logInAs();
    let body = first;
    mockApi(api, { [route]: () => body });

    expect(await fetchIt()).toEqual(first);
    body = second;
    expect(await fetchIt()).toEqual(first);
    expect(api.get).toHaveBeenCalledTimes(1);

    expect(await fetchIt(true)).toEqual(second);
  });

  test("a forced refresh during a request asks again, because that answer can be too old", async () => {
    logInAs();
    const answers = [];
    api.get.mockImplementation(() => new Promise((resolve) => answers.push(resolve)));

    const old = fetchIt();
    const forced = fetchIt(true);
    answers[0]({ data: first });
    expect(await old).toEqual(first);
    await waitFor(() => expect(answers).toHaveLength(2));
    answers[1]({ data: second });

    expect(await forced).toEqual(second);
    expect(getInitial()).toEqual(second);
  });

  test("two parts of a page asking at once share one request", async () => {
    logInAs();
    mockApi(api, { [route]: first });

    expect(await Promise.all([fetchIt(), fetchIt()])).toEqual([first, first]);
    expect(api.get).toHaveBeenCalledTimes(1);
  });

  test("is available immediately after a page reload", async () => {
    logInAs();
    mockApi(api, { [route]: first });
    await fetchIt();

    invalidateUserCache(); // memory is lost on reload, localStorage is not

    expect(getInitial()).toEqual(first);
  });

  test("keeps the last known value when a refresh fails", async () => {
    logInAs();
    mockApi(api, { [route]: first });
    await fetchIt();
    mockApi(api, { [route]: new Error("offline") });

    expect(await fetchIt(true)).toEqual(first);
  });

  test("asks for nothing when nobody is signed in", async () => {
    mockApi(api);

    expect(await fetchIt()).toBeNull();
    expect(getInitial()).toBeNull();
    expect(api.get).not.toHaveBeenCalled();
  });

  test("ignores unreadable saved data", () => {
    logInAs();
    localStorage.setItem(storageKey, "{not json");

    expect(getInitial()).toBeNull();
  });
});

test("setUserProfile merges changes into the cached and saved profile", () => {
  logInAs();
  setUserProfile({ username: "Sara", bio: "Hi" });
  setUserProfile({ bio: "New" });

  expect(getInitialProfile()).toEqual({ username: "Sara", bio: "New" });
  expect(JSON.parse(localStorage.getItem("intellecta_profile_7"))).toEqual({ username: "Sara", bio: "New" });
});
