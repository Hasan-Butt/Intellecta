// Every purple the app uses, in one place. tailwind.config.js turns this table into CSS
// variables, so a theme can recolour the whole app without touching a page.
//
//   --brand-570       fills, borders and gradients   (bg-brand-570, border-brand-570/20)
//   --brand-ink-570   the same shade used as text    (text-brand-570)
//
// Text has its own variable because a colour that is bright enough for a button is usually
// too pale to read as text. Shades run like Tailwind's: a higher number is darker.
// Light and dark both use `base`. `playful` is only used by the playful theme.
const orange = {
  25: "#FFF8EE", 50: "#FFF3E2", 100: "#FFE6C7", 200: "#FFD29B", 300: "#FFB963", 400: "#FFA13D",
  500: "#FF8F1F", 600: "#FF7F0A", 700: "#F57200", 800: "#C2410C", 900: "#7C2D12",
};
const green = {
  25: "#F4FCEC", 50: "#ECFADF", 100: "#D8F4BF", 200: "#B9E98F", 300: "#93DB5C", 400: "#74CC38",
  500: "#5CBF21", 600: "#4DB015", 700: "#43A00F", 800: "#2F7A0B", 900: "#1D4D07",
};
// Readable on white, cream and the pale tints above (at least 4.5:1).
const orangeInk = { soft: "#FFB963", mid: "#B93F00", strong: "#A83800", deep: "#6B2600" };
const greenInk = { soft: "#93DB5C", mid: "#2D750A", strong: "#286A08", deep: "#17450A" };

const { indigo, violet, purple } = require("tailwindcss/colors");

const brand = {
  20: { base: "#f5f3ff", playful: orange[25] },
  30: { base: "#f0eeff", playful: orange[50] },
  50: { base: "#ede9fe", playful: orange[100] },
  60: { base: "#e6deff", playful: orange[100] },
  80: { base: "#e3e0f7", playful: orange[100] },
  85: { base: "#ddd6fe", playful: orange[200] },
  90: { base: "#e2e2f2", playful: green[200] },
  100: { base: "#d8ceff", playful: orange[200] },
  150: { base: "#c4b5fd", playful: orange[300] },
  190: { base: "#a5a6f6", playful: green[400] },
  200: { base: "#b5a9f0", playful: green[300] },
  205: { base: "#b8b0e8", playful: green[500] },
  220: { base: "#a88fff", playful: orange[300] },
  260: { base: "#818cf8", playful: green[600] },
  300: { base: "#b464ff", playful: green[400] },
  320: { base: "#8e79e3", playful: orange[400] },
  330: { base: "#6366f1", playful: orange[500] },
  350: { base: "#5d5fef", playful: orange[500] },
  360: { base: "#7c5fe6", playful: orange[300] },
  400: { base: "#6c5dd3", playful: orange[500] },
  420: { base: "#7c3aed", playful: orange[500] },
  450: { base: "#5d4fc7", playful: orange[700] },
  460: { base: "#5d3fd3", playful: orange[400] },
  470: { base: "#512de3", playful: orange[400] },
  480: { base: "#5a4ebd", playful: orange[700] },
  485: { base: "#633ecd", playful: orange[500] },
  500: { base: "#5b4eb3", playful: orange[700] },
  505: { base: "#6d28d9", playful: orange[700] },
  510: { base: "#5a4db3", playful: orange[700] },
  515: { base: "#4f39c3", playful: orange[500] },
  520: { base: "#5d2ecc", playful: orange[600] },
  530: { base: "#572fc1", playful: orange[600] },
  540: { base: "#4c35b5", playful: orange[600] },
  550: { base: "#3a18cc", playful: orange[700] },
  555: { base: "#4c2bb8", playful: orange[600] },
  560: { base: "#4f27b8", playful: orange[600] },
  570: { base: "#451ebb", playful: orange[600] },
  580: { base: "#3b1cb8", playful: orange[600] },
  650: { base: "#6b00b3", playful: green[700], ink: greenInk.mid },
  660: { base: "#351599", playful: orange[700] },
  670: { base: "#3b1d8a", playful: orange[700] },
  800: { base: "#1e1b4b", playful: orange[900], ink: orangeInk.deep },
};
for (const [shade, colour] of Object.entries(brand)) {
  colour.ink = colour.ink || (shade < 300 ? orangeInk.soft : shade < 500 ? orangeInk.mid : orangeInk.strong);
}

// Tailwind's own purples: the indigo family becomes orange, violet and purple become green.
const recolour = (family, ramp, ink) =>
  Object.fromEntries(
    Object.keys(ramp).filter((shade) => family[shade]).map((shade) => [
      shade,
      { base: family[shade], playful: ramp[shade], ink: shade <= 300 ? ink.soft : shade < 700 ? ink.mid : shade < 800 ? ink.strong : ink.deep },
    ])
  );

const families = {
  brand,
  indigo: recolour(indigo, orange, orangeInk),
  violet: recolour(violet, green, greenInk),
  purple: recolour(purple, green, greenInk),
};

const fills = (names, matches) =>
  names
    .flatMap((family) =>
      Object.keys(families[family])
        .filter((shade) => matches(family, Number(shade)))
        .flatMap((shade) => [`.bg-${family}-${shade}`, `.from-${family}-${shade}`])
    )
    .join(",");

/** The background classes strong enough to carry white text, such as .bg-brand-570. */
const strongFills = (...names) => fills(names, (family, shade) => shade >= (family === "brand" ? 320 : 400));

/** The strong fills that stay dark in the playful theme, so their text stays white. */
const darkFills = (...names) => fills(names, (family, shade) => shade >= 800);

module.exports = { families, strongFills, darkFills };
