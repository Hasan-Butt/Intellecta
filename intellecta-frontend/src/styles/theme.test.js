import fs from "fs";
import path from "path";
import { darkFills, families, strongFills } from "../../brand-colors";
import { themeColor } from "../utils/themeColor";

const src = path.resolve(__dirname, "..");
const read = (file) => fs.readFileSync(path.join(src, file), "utf8");

const pages = (dir) =>
  fs.readdirSync(path.join(src, dir), { withFileTypes: true }).flatMap((entry) => {
    const name = `${dir}/${entry.name}`;
    if (entry.isDirectory()) return pages(name);
    return name.endsWith(".jsx") && !name.endsWith(".test.jsx") ? [name] : [];
  });

const rgb = (hex) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16));

const luminance = (hex) => {
  const [r, g, b] = rgb(hex).map((v) => v / 255).map((v) => (v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4));
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
};

const contrast = (a, b) => {
  const [dark, light] = [luminance(a), luminance(b)].sort((x, y) => x - y);
  return (light + 0.05) / (dark + 0.05);
};

const isPurple = (hex) => {
  const [r, g, b] = rgb(hex);
  const strongest = Math.max(r, g, b);
  return b === strongest && strongest - Math.min(r, g, b) > 60 && r > g - 5;
};

const playful = Object.fromEntries(
  [...read("styles/playful.css").matchAll(/(--[\w-]+):\s*(#[0-9A-F]{6});/gi)].map((m) => [m[1], m[2]])
);

test("the purple detector knows a purple from a blue, a pink and a grey", () => {
  expect(["#451EBB", "#7C3AED", "#A855F7", "#6366F1"].every(isPurple)).toBe(true);
  expect(["#3B82F6", "#EC4899", "#1B2440", "#F9F9FF"].some(isPurple)).toBe(false);
});

// A purple written straight into a page stays purple in the playful theme. Use brand-* or a token.
test("pages take their purples from the theme", () => {
  // Subject colours are data: the chosen one is stored with the subject.
  const allowed = { "pages/SubjectFolder/SubjectFolderpage.jsx": ["#7c3aed"], "pages/HomePage.jsx": ["#8B5CF6"] };
  const found = [...pages("pages"), ...pages("components")].flatMap((file) =>
    (read(file).match(/#[0-9a-f]{6}\b/gi) || [])
      .filter((hex) => isPurple(hex) && !allowed[file]?.includes(hex))
      .map((hex) => `${file} ${hex}`)
  );
  expect(found).toEqual([]);
});

test("chart colours from the server keep their exact shade in light and dark", () => {
  for (const hex of ["#6C5DD3", "#5D5FEF", "#A5A6F6", "#E2E2F2", "#E6DEFF"]) {
    const shade = themeColor(hex).match(/--brand-(\d+)/)[1];
    expect(families.brand[shade].base.toLowerCase()).toBe(hex.toLowerCase());
  }
  expect(themeColor("#34D399")).toBe("#34D399");
  expect(themeColor(undefined)).toBeUndefined();
});

describe("playful text is readable", () => {
  test.each(["--text-primary", "--text-secondary", "--text-muted", "--text-subtle", "--primary-accent-text", "--primary-accent-ink"])(
    "%s on the page and on cards",
    (token) => {
      for (const background of ["--bg-page", "--bg-card", "--bg-pill"]) {
        expect(contrast(playful[token], playful[background])).toBeGreaterThanOrEqual(4.5);
      }
    }
  );

  test("text on orange and green fills", () => {
    const strong = strongFills(...Object.keys(families)).split(",");
    const dark = darkFills(...Object.keys(families)).split(",");
    const fills = Object.entries(families).flatMap(([family, shades]) =>
      Object.entries(shades)
        .filter(([shade]) => strong.includes(`.bg-${family}-${shade}`))
        .map(([shade, { playful: hex }]) => [
          `${family}-${shade}`,
          contrast(dark.includes(`.bg-${family}-${shade}`) ? "#FFFFFF" : playful["--on-brand"], hex),
        ])
    );
    expect(fills.length).toBeGreaterThan(10);
    expect(fills.filter(([, ratio]) => ratio < 4.5)).toEqual([]);
  });
});
