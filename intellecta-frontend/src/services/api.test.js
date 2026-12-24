import api from "./api";

const { location } = window;
let sent;

function respondWith(status, data = {}) {
  api.defaults.adapter = (config) => {
    sent = config;
    const response = { status, data, config, headers: {} };
    return status < 400 ? Promise.resolve(response) : Promise.reject(Object.assign(new Error(`HTTP ${status}`), { config, response }));
  };
}

beforeEach(() => {
  delete window.location;
  window.location = { href: "/somewhere" };
});

afterEach(() => { window.location = location; });

test("sends the saved token as a bearer header", async () => {
  localStorage.setItem("intellecta_token", "abc");
  respondWith(200, { ok: true });

  const res = await api.get("/notes/user/7");

  expect(res.data).toEqual({ ok: true });
  expect(sent.headers.Authorization).toBe("Bearer abc");
});

test("sends no authorization header without a token", async () => {
  respondWith(200);

  await api.post("/auth/login", { email: "a@b.c" });

  expect(sent.headers.Authorization).toBeUndefined();
});

test.each([401, 403])("a %i sends the user to the login page and still rejects", async (status) => {
  respondWith(status);

  await expect(api.get("/users/7/profile")).rejects.toMatchObject({ response: { status } });

  expect(window.location.href).toBe("/login");
});

test.each(["/auth/login", "/auth/google", "/auth/register"])("a 401 from %s is left to the form", async (url) => {
  respondWith(401);

  await expect(api.post(url, {})).rejects.toThrow();

  expect(window.location.href).toBe("/somewhere");
});

test("other failures do not redirect", async () => {
  respondWith(500);
  await expect(api.get("/quizzes")).rejects.toThrow("HTTP 500");

  api.defaults.adapter = () => Promise.reject(new Error("Network Error"));
  await expect(api.get("/quizzes")).rejects.toThrow("Network Error");

  expect(window.location.href).toBe("/somewhere");
});
