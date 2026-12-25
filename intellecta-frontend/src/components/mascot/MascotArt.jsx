import "./mascot.css";

const LINE = "#4A1420";
const outline = { stroke: LINE, strokeWidth: 4, strokeLinecap: "round", strokeLinejoin: "round" };

const EYES = {
  open: (x) => (
    <g className="mascot-blink">
      <ellipse cx={x} cy="70" rx="5.5" ry="7" fill={LINE} />
      <circle cx={x + 2} cy="67" r="2" fill="#fff" />
    </g>
  ),
  smiling: (x) => <path d={`M${x - 7} 72q7-10 14 0`} fill="none" {...outline} />,
};

const FACES = {
  idle: { eye: EYES.open, mouth: <path d="M54 89q6 6 12 0" fill="none" {...outline} strokeWidth="3.5" /> },
  happy: { eye: EYES.smiling, mouth: <path d="M51 87q9 12 18 0" fill="none" {...outline} strokeWidth="3.5" /> },
  cheering: { eye: EYES.smiling, mouth: <path d="M50 86h20q-2 14-10 14t-10-14Z" fill="#FF9AA2" {...outline} strokeWidth="3.5" /> },
  concerned: {
    eye: EYES.open,
    mouth: <path d="M53 92q7-7 14 0" fill="none" {...outline} strokeWidth="3.5" />,
    extra: (
      <>
        <path d="M33 50l12-5M87 50l-12-5" fill="none" {...outline} />
        <path className="mascot-sweat" d="M101 46q6 8 0 12q-7-3 0-12Z" fill="#7CC7F2" {...outline} strokeWidth="2.5" />
      </>
    ),
  },
};

const Limb = ({ d, className }) => (
  <g className={className}>
    <path d={d} fill="none" {...outline} strokeWidth="11" />
    <path d={d} fill="none" stroke="#E4342B" strokeWidth="5" strokeLinecap="round" />
  </g>
);

/**
 * The tomato from our logo as a character. `mood` is idle, happy, cheering or concerned.
 * All movement is CSS (mascot.css) and stops when the device asks for reduced motion.
 */
export default function MascotArt({ mood = "idle", walking = false, className = "" }) {
  const { eye, mouth, extra } = FACES[mood];
  return (
    <svg viewBox="0 0 120 134" aria-hidden="true" className={`mascot ${className}`} data-mood={mood} data-walking={walking}>
      <g className="mascot-leg mascot-leg-left">
        <path d="M47 108v12" {...outline} strokeWidth="6" />
        <path d="M34 128q0-9 10-9h9v9Z" fill="#2F7FC8" {...outline} />
      </g>
      <g className="mascot-leg mascot-leg-right">
        <path d="M73 108v12" {...outline} strokeWidth="6" />
        <path d="M86 128q0-9-10-9h-9v9Z" fill="#2F7FC8" {...outline} />
      </g>
      <g className="mascot-body">
        <Limb className="mascot-arm mascot-arm-left" d="M20 80q-10 4-10 15" />
        <Limb className="mascot-arm mascot-arm-right" d="M100 80q10 4 10 15" />
        <path d="M60 34c28-8 46 10 46 37 0 26-19 41-46 41S14 97 14 71c0-27 18-45 46-37Z" fill="#E4342B" {...outline} />
        <path d="M23 66q1-17 14-23" fill="none" stroke="#fff" strokeOpacity=".45" strokeWidth="6" strokeLinecap="round" />
        <path d="M22 91q12 16 38 16t38-16q-8 21-38 21T22 91Z" fill="#B3201F" fillOpacity=".55" />
        <g className="mascot-leaves">
          <path d="M60 36q-3-12 5-19" fill="none" stroke={LINE} strokeWidth="10" strokeLinecap="round" />
          <path d="M60 36q-3-12 5-19" fill="none" stroke="#3E9B35" strokeWidth="4" strokeLinecap="round" />
          <path d="M60 32c8-7 19-8 30-2-5 1-8 3-9 7-5-1-8 0-10 3 1 4 0 8-3 12-3-4-5-7-8-8-3 1-6 4-9 8-3-4-3-8-2-12-3-3-6-4-10-3-2-4-5-6-9-7 11-6 22-5 30 2Z" fill="#3E9B35" {...outline} strokeWidth="3.5" />
        </g>
        <ellipse cx="29" cy="86" rx="6" ry="4" fill="#FF9AA2" />
        <ellipse cx="91" cy="86" rx="6" ry="4" fill="#FF9AA2" />
        {[43, 77].map((x) => (
          <g key={x}>
            <circle cx={x} cy="70" r="15.5" fill="#FFF3E6" stroke={LINE} strokeWidth="7" />
            <circle cx={x} cy="70" r="15.5" fill="none" stroke="#F2B632" strokeWidth="3.5" />
            {eye(x)}
          </g>
        ))}
        <path d="M58 67q2-2 4 0" fill="none" {...outline} strokeWidth="5" />
        {mouth}
        {extra}
      </g>
    </svg>
  );
}
