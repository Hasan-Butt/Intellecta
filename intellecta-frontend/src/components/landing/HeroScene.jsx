import { useEffect, useMemo, useRef } from "react";
import { Canvas, useFrame } from "@react-three/fiber";
import { BackSide, CapsuleGeometry, CatmullRomCurve3, ExtrudeGeometry, MathUtils, Shape, SphereGeometry, TubeGeometry, Vector3 } from "three";

// The colours of the drawing in MascotArt.jsx.
const RED = "#E4342B";
const GREEN = "#3E9B35";
const GOLD = "#F2B632";
const BLUE = "#2F7FC8";
const LINE = "#4A1420";
const CREAM = "#FFF3E6";

const { damp } = MathUtils;

/** A shape with the thick dark outline of the logo: the same geometry again, a little larger and inside out. */
function Outlined({ geometry, shell = geometry, color, outline = 1.045, children, ...props }) {
  return (
    <group {...props}>
      <mesh geometry={geometry}><meshStandardMaterial color={color} roughness={0.38} /></mesh>
      <mesh geometry={shell} scale={outline}><meshBasicMaterial color={LINE} side={BackSide} /></mesh>
      {children}
    </group>
  );
}

function tomato() {
  const geometry = new SphereGeometry(1, 64, 48);
  const points = geometry.attributes.position;
  const point = new Vector3();
  for (let i = 0; i < points.count; i++) {
    point.fromBufferAttribute(points, i);
    const around = Math.atan2(point.z, point.x);
    const side = Math.hypot(point.x, point.z);
    const lobes = 1 + 0.03 * side * Math.cos(around * 6);
    const dent = point.y > 0 ? 0.16 * Math.exp(-(side * side) / 0.09) : 0;
    points.setXYZ(i, point.x * 1.1 * lobes, point.y * 0.95 - dent, point.z * 1.04 * lobes);
  }
  geometry.computeVertexNormals();
  return geometry;
}

/** A leaf that lies on the tomato: it follows the same curve as the body and lifts at the tip. `grow` makes the outline. */
function leaf(grow = 0) {
  const shape = new Shape();
  shape.moveTo(0, 0);
  shape.quadraticCurveTo(0.3, 0.32, 0, 0.8);
  shape.quadraticCurveTo(-0.3, 0.32, 0, 0);
  const geometry = new ExtrudeGeometry(shape, {
    depth: 0.05, bevelEnabled: true, bevelSize: 0.03 + grow, bevelThickness: 0.03 + grow, bevelSegments: 3, curveSegments: 14,
  });
  const points = geometry.attributes.position;
  for (let i = 0; i < points.count; i++) {
    const out = points.getY(i);
    const top = 0.95 * Math.sqrt(1 - Math.min(1, out / 1.13) ** 2);
    points.setXYZ(i, -points.getX(i), top + 0.04 + points.getZ(i) + 0.5 * Math.max(0, out - 0.45) ** 2, out);
  }
  geometry.computeVertexNormals();
  return geometry;
}

const tube = (points, radius) =>
  new TubeGeometry(new CatmullRomCurve3(points.map((p) => new Vector3(...p))), 24, radius, 10);

function Eye({ x, lid }) {
  return (
    <group position={[x, 0.1, 1.0]} rotation={[0, x * 0.45, 0]}>
      <mesh rotation={[Math.PI / 2, 0, 0]}><cylinderGeometry args={[0.33, 0.33, 0.04, 40]} /><meshStandardMaterial color={CREAM} roughness={0.25} /></mesh>
      <mesh><torusGeometry args={[0.34, 0.085, 14, 48]} /><meshBasicMaterial color={LINE} /></mesh>
      <mesh position={[0, 0, 0.045]}><torusGeometry args={[0.34, 0.055, 14, 48]} /><meshStandardMaterial color={GOLD} roughness={0.25} metalness={0.25} /></mesh>
      <group ref={lid} position={[0, 0, 0.04]}>
        <mesh scale={[0.12, 0.155, 0.05]}><sphereGeometry args={[1, 24, 16]} /><meshBasicMaterial color={LINE} /></mesh>
        <mesh position={[0.045, 0.065, 0.045]} scale={[0.042, 0.042, 0.02]}><sphereGeometry args={[1, 12, 8]} /><meshBasicMaterial color="#FFFFFF" /></mesh>
      </group>
    </group>
  );
}

const Arm = ({ shapes }) => (
  <>
    <Outlined geometry={shapes.arm} color={RED} outline={1.1} />
    <Outlined geometry={shapes.hand} color={RED} outline={1.22} position={[0.34, -0.38, 0.12]} />
  </>
);

function Tomo({ pointer, cheer }) {
  const root = useRef(null);
  const body = useRef(null);
  const waving = useRef(null);
  const leftArm = useRef(null);
  const lids = [useRef(null), useRef(null)];
  const cheerStart = useRef(-10);
  const asked = useRef(cheer);
  const shapes = useMemo(() => ({
    body: tomato(),
    leaf: leaf(),
    leafShell: leaf(0.035),
    stem: tube([[0, 0, 0], [0.02, 0.16, 0], [0.12, 0.34, 0]], 0.07),
    arm: tube([[0, 0, 0], [0.24, -0.1, 0.06], [0.34, -0.36, 0.12]], 0.095),
    hand: new SphereGeometry(0.135, 20, 14),
    leg: new CapsuleGeometry(0.09, 0.2, 6, 14),
    shoe: new SphereGeometry(0.24, 24, 16),
    mouth: tube([[-0.17, 0.05, 0], [-0.09, -0.05, 0.03], [0, -0.085, 0.04], [0.09, -0.05, 0.03], [0.17, 0.05, 0]], 0.026),
    bridge: tube([[-0.09, 0, 0], [0, 0.05, 0.04], [0.09, 0, 0]], 0.045),
  }), []);
  useEffect(() => () => Object.values(shapes).forEach((shape) => shape.dispose()), [shapes]);

  useFrame(({ clock }, delta) => {
    const now = clock.elapsedTime;
    if (asked.current !== cheer) {
      asked.current = cheer;
      cheerStart.current = now;
    }
    const cheering = now - cheerStart.current < 1.25;
    const hop = cheering ? Math.abs(Math.sin((now - cheerStart.current) * 7.5)) * 0.3 : 0;
    root.current.position.y = damp(root.current.position.y, hop, 18, delta);
    root.current.rotation.y = damp(root.current.rotation.y, pointer.current.x * 0.55, 5, delta);
    root.current.rotation.x = damp(root.current.rotation.x, -pointer.current.y * 0.22, 5, delta);
    const breath = Math.sin(now * 2.1) * 0.014;
    body.current.scale.set(1 + breath, 1 - breath, 1 + breath);
    waving.current.rotation.z = damp(waving.current.rotation.z, 1.5 + Math.sin(now * (cheering ? 16 : 5)) * 0.28, 12, delta);
    leftArm.current.rotation.z = damp(leftArm.current.rotation.z, cheering ? -1.6 : 0, 12, delta);
    const blink = now % 4.2 < 0.13 ? 0.1 : 1;
    lids.forEach((lid) => { lid.current.scale.y = blink; });
  });

  return (
    <group ref={root}>
      {[-1, 1].map((side) => (
        <group key={side} position={[side * 0.36, -1.05, 0.05]}>
          <Outlined geometry={shapes.leg} color={LINE} />
          <Outlined geometry={shapes.shoe} color={BLUE} outline={1.13} position={[side * 0.05, -0.23, 0.12]} scale={[1, 0.62, 1.35]} />
        </group>
      ))}
      <group ref={body}>
        <Outlined geometry={shapes.body} color={RED} />
        <group ref={waving} position={[0.98, -0.12, 0.1]}><Arm shapes={shapes} /></group>
        <group scale={[-1, 1, 1]}>
          <group ref={leftArm} position={[0.98, -0.12, 0.1]}><Arm shapes={shapes} /></group>
        </group>
        {[0, 1, 2, 3, 4, 5].map((i) => (
          <Outlined key={i} geometry={shapes.leaf} shell={shapes.leafShell} outline={1} color={GREEN} rotation={[0, (i * Math.PI) / 3 + 0.26, 0]} />
        ))}
        <Outlined geometry={shapes.stem} color={GREEN} outline={1.12} position={[0, 0.95, 0]} />
        <Eye x={-0.39} lid={lids[0]} />
        <Eye x={0.39} lid={lids[1]} />
        <mesh geometry={shapes.bridge} position={[0, 0.13, 1.1]}><meshBasicMaterial color={LINE} /></mesh>
        <mesh geometry={shapes.mouth} position={[0, -0.36, 1.03]}><meshBasicMaterial color={LINE} /></mesh>
        {[-1, 1].map((side) => (
          <mesh key={side} position={[side * 0.68, -0.27, 0.8]} rotation={[0, side * 0.7, 0]} scale={[0.13, 0.085, 0.03]}>
            <sphereGeometry args={[1, 20, 12]} /><meshBasicMaterial color="#FF9AA2" />
          </mesh>
        ))}
      </group>
    </group>
  );
}

/** Floats up and down, and drifts a little against the pointer for depth. */
function Float({ position, speed, pointer, children }) {
  const group = useRef(null);
  useFrame(({ clock }) => {
    const t = clock.elapsedTime * speed + position[0];
    group.current.position.set(
      position[0] - pointer.current.x * 0.12 * position[2],
      position[1] + Math.sin(t) * 0.12 + pointer.current.y * 0.1,
      position[2]
    );
    group.current.rotation.set(Math.sin(t * 0.7) * 0.18, Math.sin(t * 0.5) * 0.5, Math.cos(t * 0.6) * 0.14);
  });
  return <group ref={group}>{children}</group>;
}

const Box = ({ size, color, position }) => (
  <group position={position}>
    <mesh><boxGeometry args={size} /><meshStandardMaterial color={color} roughness={0.5} /></mesh>
    <mesh scale={size.map((side) => 1 + 0.07 / side)}><boxGeometry args={size} /><meshBasicMaterial color={LINE} side={BackSide} /></mesh>
  </group>
);

const Books = () => (
  <group rotation={[0.35, -0.5, 0.1]} scale={0.8}>
    <Box size={[0.95, 0.2, 0.68]} color={BLUE} position={[0, 0, 0]} />
    <Box size={[0.86, 0.17, 0.62]} color={GOLD} position={[0.05, 0.2, 0.02]} />
    <Box size={[0.8, 0.15, 0.58]} color={GREEN} position={[-0.03, 0.37, 0]} />
  </group>
);

const Timer = () => (
  <group scale={0.42}>
    <mesh rotation={[Math.PI / 2, 0, 0]}><cylinderGeometry args={[0.9, 0.9, 0.18, 48]} /><meshStandardMaterial color="#FFFFFF" roughness={0.4} /></mesh>
    <mesh><torusGeometry args={[0.92, 0.2, 16, 56]} /><meshBasicMaterial color={LINE} /></mesh>
    <mesh position={[0, 0, 0.09]}><torusGeometry args={[0.92, 0.14, 16, 56]} /><meshStandardMaterial color={GREEN} roughness={0.4} /></mesh>
    <mesh position={[0, 0.27, 0.14]}><boxGeometry args={[0.1, 0.6, 0.06]} /><meshBasicMaterial color={LINE} /></mesh>
    <mesh position={[0.17, -0.02, 0.14]}><boxGeometry args={[0.42, 0.1, 0.06]} /><meshBasicMaterial color={LINE} /></mesh>
  </group>
);

function Star() {
  const geometry = useMemo(() => {
    const shape = new Shape();
    for (let i = 0; i < 10; i++) {
      const angle = Math.PI / 2 + (i * Math.PI) / 5;
      const r = i % 2 ? 0.17 : 0.34;
      shape[i ? "lineTo" : "moveTo"](Math.cos(angle) * r, Math.sin(angle) * r);
    }
    shape.closePath();
    const star = new ExtrudeGeometry(shape, { depth: 0.08, bevelEnabled: true, bevelSize: 0.05, bevelThickness: 0.05, bevelSegments: 4 });
    return star.center();
  }, []);
  useEffect(() => () => geometry.dispose(), [geometry]);
  return <Outlined geometry={geometry} color={GOLD} outline={1.14} />;
}

/** The mascot in 3D. It looks at the pointer, and hops when `cheer` changes. Nothing is drawn while `playing` is false. */
export default function HeroScene({ playing, cheer, onReady }) {
  const pointer = useRef({ x: 0, y: 0 });
  useEffect(() => {
    const move = (e) => {
      pointer.current = { x: (e.clientX / window.innerWidth) * 2 - 1, y: 1 - (e.clientY / window.innerHeight) * 2 };
    };
    window.addEventListener("pointermove", move, { passive: true });
    return () => window.removeEventListener("pointermove", move);
  }, []);

  return (
    <Canvas
      aria-hidden="true"
      flat // Keeps the colours as they are in the drawing.
      frameloop={playing ? "always" : "never"}
      dpr={[1, 2]}
      camera={{ position: [0, 0.05, 7.2], fov: 37 }}
      gl={{ antialias: true, alpha: true, powerPreference: "low-power" }}
      onCreated={() => requestAnimationFrame(onReady)}
      style={{ position: "absolute", inset: "-8%", width: "116%", height: "116%" }}
    >
      <ambientLight intensity={1.7} />
      <directionalLight position={[3, 5, 6]} intensity={1.9} />
      <directionalLight position={[-5, 1, 2]} intensity={0.7} color="#FFD9A8" />
      <Tomo pointer={pointer} cheer={cheer} />
      <mesh position={[0, -1.5, 0]} rotation={[-Math.PI / 2, 0, 0]} scale={[1.15, 0.6, 1]}>
        <circleGeometry args={[1, 40]} /><meshBasicMaterial color={LINE} transparent opacity={0.16} />
      </mesh>
      <Float position={[-1.5, -0.95, 0.5]} speed={1.1} pointer={pointer}><Books /></Float>
      <Float position={[1.55, 1.05, -0.4]} speed={0.9} pointer={pointer}><Timer /></Float>
      <Float position={[-1.45, 1.1, 0.2]} speed={1.3} pointer={pointer}><Star /></Float>
    </Canvas>
  );
}
