import { motion } from "framer-motion";

const COLOURS = ["var(--primary-accent)", "var(--color-teal)", "var(--color-flame)", "#FFD23F", "#E4342B"];
const SHAPES = ["rounded-sm", "rounded-full", "rounded-[0_100%]"];

// Spread by index rather than at random, so every burst looks balanced.
const PIECES = Array.from({ length: 48 }, (_, i) => {
  const angle = (i / 48) * Math.PI * 2;
  const reach = 170 + ((i * 53) % 190);
  return {
    x: Math.cos(angle) * reach,
    y: Math.sin(angle) * reach * 0.8,
    spin: 180 + ((i * 97) % 360),
    size: 10 + (i % 3) * 4,
    delay: (i % 5) * 0.03,
    colour: COLOURS[i % COLOURS.length],
    shape: SHAPES[i % SHAPES.length],
  };
});

export default function Confetti() {
  return (
    <div data-testid="confetti" aria-hidden="true" className="pointer-events-none absolute inset-0 flex items-center justify-center">
      {PIECES.map((piece, i) => (
        <motion.span
          key={i}
          className={`absolute ${piece.shape}`}
          style={{ width: piece.size, height: piece.size, background: piece.colour }}
          initial={{ x: 0, y: 0, scale: 0, opacity: 1 }}
          animate={{ x: piece.x, y: [0, piece.y, piece.y + 180], scale: 1, rotate: piece.spin, opacity: [1, 1, 0] }}
          transition={{ duration: 1.9, delay: piece.delay, ease: "easeOut" }}
        />
      ))}
    </div>
  );
}
