import fs from "fs";
import path from "path";

const read = (file) => fs.readFileSync(path.join(__dirname, "..", file), "utf8");
const { source, headers } = JSON.parse(read("vercel.json")).headers[0];
const header = (name) => headers.find(({ key }) => key === name)?.value;
const policy = Object.fromEntries(
  header("Content-Security-Policy").split("; ").map((rule) => {
    const [name, ...sources] = rule.split(" ");
    return [name, sources];
  })
);

test("every page is sent with the security headers", () => {
  expect(source).toBe("/(.*)");
  expect(header("X-Frame-Options")).toBe("DENY");
  expect(header("X-Content-Type-Options")).toBe("nosniff");
  expect(policy["frame-ancestors"]).toEqual(["'none'"]);
  expect(policy["form-action"]).toEqual(["'self'"]);
  expect(policy["base-uri"]).toEqual(["'self'"]);
  expect(policy["object-src"]).toEqual(["'none'"]);
  expect(policy["default-src"]).toEqual(["'self'"]);
});

test("scripts can only come from the listed places", () => {
  const tooOpen = ["'unsafe-inline'", "'unsafe-eval'", "*", "https:", "data:", "blob:"];

  expect(policy["script-src"].filter((from) => tooOpen.includes(from))).toEqual([]);
});

test("the production API is allowed", () => {
  const api = read(".env.production").match(/^REACT_APP_API_URL=(.+)$/m)[1];

  expect(policy["connect-src"]).toContain(new URL(api).origin);
});

test("login, videos, uploads and fonts are allowed", () => {
  expect(policy["script-src"]).toEqual(
    expect.arrayContaining(["'self'", "https://accounts.google.com/gsi/client", "https://www.youtube.com"])
  );
  expect(policy["frame-src"]).toEqual(
    expect.arrayContaining(["https://www.youtube.com", "https://accounts.google.com/gsi/"])
  );
  expect(policy["connect-src"]).toEqual(
    expect.arrayContaining(["https://*.uploadthing.com", "https://accounts.google.com/gsi/"])
  );
  expect(policy["style-src"]).toEqual(expect.arrayContaining(["https://fonts.googleapis.com", "https://rsms.me"]));
  expect(policy["font-src"]).toEqual(expect.arrayContaining(["https://fonts.gstatic.com", "https://rsms.me"]));
});

test.each(["public/index.html", "public/offline.html"])("%s has no script the policy would block", (file) => {
  const page = new DOMParser().parseFromString(read(file), "text/html");
  const inline = [...page.querySelectorAll("script:not([src])")].filter(({ type }) => type !== "application/ld+json");
  const handlers = [...page.querySelectorAll("*")].flatMap((element) =>
    element.getAttributeNames().filter((name) => name.startsWith("on"))
  );

  expect(inline).toEqual([]);
  expect(handlers).toEqual([]);
});
