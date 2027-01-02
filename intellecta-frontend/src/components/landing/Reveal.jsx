import { motion, useReducedMotion } from "framer-motion";

/** Lets its content rise into place the first time it is scrolled into view. */
export default function Reveal({ children, delay = 0, className }) {
  const still = useReducedMotion();
  if (still) return <div className={className}>{children}</div>;
  return (
    <motion.div
      className={className}
      initial={{ opacity: 0, y: 36 }}
      whileInView={{ opacity: 1, y: 0 }}
      viewport={{ once: true, margin: "0px 0px -60px 0px" }}
      transition={{ type: "spring", stiffness: 170, damping: 20, delay }}
    >
      {children}
    </motion.div>
  );
}
