// The server picks chart colours itself, and some are purples. These are the same shades the theme
// owns, so they can follow it. They look identical in light and dark.
const SERVER_PURPLES = {
  "#6c5dd3": "rgb(var(--brand-400))",
  "#5d5fef": "rgb(var(--brand-350))",
  "#a5a6f6": "rgb(var(--brand-190))",
  "#e2e2f2": "rgb(var(--brand-90))",
  "#e6deff": "rgb(var(--brand-60))",
};

/** A colour from the server, as the current theme shows it. Other colours are returned unchanged. */
export const themeColor = (color) => SERVER_PURPLES[color?.toLowerCase()] || color;
