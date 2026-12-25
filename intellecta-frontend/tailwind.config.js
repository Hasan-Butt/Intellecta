const plugin = require("tailwindcss/plugin");
const { families, strongFills, darkFills } = require("./brand-colors");

const channels = (hex) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16)).join(" ");
const mapShades = (makeValue) =>
  Object.fromEntries(
    Object.entries(families).map(([family, shades]) => [
      family,
      Object.fromEntries(Object.keys(shades).map((shade) => [shade, makeValue(family, shade)])),
    ])
  );
const variables = (fill, ink) =>
  Object.fromEntries(
    Object.entries(families).flatMap(([family, shades]) =>
      Object.entries(shades).flatMap(([shade, colour]) => [
        [`--${family}-${shade}`, channels(colour[fill])],
        [`--${family}-ink-${shade}`, channels(colour[ink])],
      ])
    )
  );

/** @type {import('tailwindcss').Config} */
module.exports = {
  darkMode: 'class',
  content: ["./src/**/*.{js,jsx,ts,tsx}"],
  theme: {
    extend: {
      colors: {
        ...mapShades((family, shade) => `rgb(var(--${family}-${shade}) / <alpha-value>)`),
        border: "hsl(var(--border))",
        input: "hsl(var(--input))",
        ring: "hsl(var(--ring))",
        background: "hsl(var(--background))",
        foreground: "hsl(var(--foreground))",
        primary: {
          DEFAULT: "hsl(var(--primary))",
          foreground: "hsl(var(--primary-foreground))",
        },
        theme: {
          page: "var(--bg-page)",
          surface: "var(--bg-surface)",
          sidebar: "var(--bg-sidebar)",
          navbar: "var(--bg-navbar)",
          subtle: "var(--bg-subtle)",
          elevated: "var(--bg-elevated)",
          border: "var(--border-subtle)",
          text: "var(--text-primary)",
          muted: "var(--text-secondary)",
          accent: "var(--primary-accent)",
        },
      },
      textColor: mapShades((family, shade) => `rgb(var(--${family}-ink-${shade}) / <alpha-value>)`),
      borderRadius: {
        lg: "var(--radius)",
        md: "calc(var(--radius) - 2px)",
        sm: "calc(var(--radius) - 4px)",
      },
      // Cap the heaviest utilities at 700 so the UI fonts never trigger
      // browser-synthesised faux bold (which renders much heavier than intended).
      fontWeight: {
        extrabold: "700",
        black: "700",
      },
    },
  },
  plugins: [
    plugin(({ addBase }) => {
      addBase({
        ":root": variables("base", "base"),
        ".playful": variables("playful", "ink"),
        // Inherited by everything on the fill. styles/playful.css uses these two for text and edges.
        [strongFills("brand", "indigo")]: { "--on-fill": "var(--on-brand)", "--fill-edge": "var(--edge-brand)" },
        [strongFills("violet", "purple")]: { "--on-fill": "var(--on-brand)", "--fill-edge": "var(--edge-green)" },
        [darkFills(...Object.keys(families))]: { "--on-fill": "#FFFFFF" },
        ".bg-primary": { "--fill-edge": "var(--edge-brand)" },
        [`.playful :is(button, a, label, [role="button"]):is(.bg-primary,${strongFills(...Object.keys(families))})`]: {
          boxShadow: "0 5px 0 0 var(--fill-edge)",
        },
        [`.playful :is(div, section, article):is(${strongFills(...Object.keys(families))}):is(.rounded-2xl, .rounded-3xl, [class*="rounded-["])`]: {
          boxShadow: "0 7px 0 0 var(--fill-edge)",
        },
      });
    }),
  ],
}
