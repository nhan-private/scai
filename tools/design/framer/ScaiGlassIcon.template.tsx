// SCAI · icon kính sáu lớp. Sinh từ tools/design trong kho mã SCAI (glyphs.mjs, tokens.mjs): sửa ở đó rồi chạy build.mjs.
// Lớp, từ dưới lên: 1 bóng nền · 2 vỏ kính · 3 kính mờ · 4 khúc xạ · 5 biểu tượng · 6 điểm sáng. Ánh sáng luôn từ góc trên trái.
import * as React from "react"
import { useId, useState } from "react"
import { motion, useMotionValue, useReducedMotion, useSpring, useTransform } from "framer-motion"
import { addPropertyControls, ControlType } from "framer"

type Part = string | { d: string; fill?: boolean; w?: number }
const GLYPHS: Record<string, [string, Part[]]> = __GLYPHS__
const TONES: Record<string, any> = __TONES__
const GLASS: Record<"light" | "dark", any> = __GLASS__
const INK = __INK__
const FOCUS = __FOCUS__
const S = __SHAPE__

type Layer = "shadow" | "shell" | "frost" | "refraction" | "symbol" | "specular"
const ORDER: Layer[] = ["shadow", "shell", "frost", "refraction", "symbol", "specular"]
const RELEASE = { type: "spring" as const, stiffness: __STIFF__, damping: __DAMP__, mass: 1 }
const PRESS = { duration: 0.11, ease: [0, 0, 0.58, 1] as const }
const CALM = { duration: 0.2, ease: [0.22, 1, 0.36, 1] as const }

interface Props {
    glyph: string; tone: string; shape: "tile" | "round" | "vivid" | "line"; size: number; theme: "dark" | "light"
    state: "auto" | "rest" | "hover" | "pressed" | "focus" | "active"; spread: number; layer: "all" | Layer; parallax: boolean; onPicture: boolean; label: string
    style?: React.CSSProperties
}

/**
 * @framerSupportedLayoutWidth auto
 * @framerSupportedLayoutHeight auto
 */
export default function ScaiGlassIcon(props: Partial<Props>) {
    const { glyph = "camera", tone = "blue", shape = "tile", size = 56, theme = "dark", state = "auto", spread = 0, layer = "all", parallax = true, onPicture = false, label = "", style } = props
    const id = useId().replace(/:/g, "")
    const reduced = useReducedMotion()
    const [hover, setHover] = useState(false), [down, setDown] = useState(false), [focus, setFocus] = useState(false)
    const px = useSpring(useMotionValue(0), { stiffness: 260, damping: 26, mass: 0.6 }), py = useSpring(useMotionValue(0), { stiffness: 260, damping: 26, mass: 0.6 })
    const auto = state === "auto"
    const st = { hover: auto ? hover : state === "hover", down: auto ? down : state === "pressed", focus: auto ? focus : state === "focus", active: state === "active" }

    const g = GLASS[theme], t = TONES[tone] ?? TONES.blue, tt = t[theme], vivid = shape === "vivid", line = shape === "line"
    const k = size / 40, small = size < S.plainBelow, r = shape === "round" ? size / 2 : size * S.corner
    const parts = (GLYPHS[glyph] ?? GLYPHS.camera)[1]
    const sym = line ? size : size * (glyph === "logo" ? S.logo : S.symbol)
    const show = (l: Layer) => layer === "all" || layer === l
    const depthOf: Record<Layer, number> = { shadow: 0, shell: 0, frost: 0, refraction: -1.6, symbol: 0.8, specular: 2.2 }
    const fill: React.CSSProperties = { position: "absolute", inset: 0, borderRadius: r }

    const base = vivid
        ? "radial-gradient(80% 60% at 70% 105%, rgba(140,200,255,.55), rgba(140,200,255,0) 70%), linear-gradient(165deg, #3D9BFF -10%, #0056DA 82%)"
        : `radial-gradient(90% 70% at 72% 105%, ${st.active ? tt.glow : tt.tint}, transparent 70%), linear-gradient(162deg, ${g.bodyHi} 0%, ${g.bodyLo} 62%), linear-gradient(${tt.tint}, ${tt.tint})${onPicture ? ", linear-gradient(__PICTURE__, __PICTURE__)" : ""}`
    const shadow = st.down
        ? `0 ${k}px ${k}px ${g.shadow1}, 0 ${2 * k}px ${5 * k}px ${-2 * k}px ${g.shadow2}`
        : `0 ${k}px ${1.5 * k}px ${g.shadow1}, 0 ${(st.hover ? 6 : 3) * k}px ${(st.hover ? 14 : 8) * k}px ${-2 * k}px ${g.shadow2}, 0 ${(st.hover ? 18 : 12) * k}px ${(st.hover ? 30 : 22) * k}px ${-12 * k}px ${g.shadow3}`
    const rimW = Math.max(1, 0.75 * k)
    const rim = vivid
        ? "linear-gradient(155deg, rgba(255,255,255,.85), rgba(255,255,255,.12) 40%, rgba(255,255,255,.05) 62%, rgba(140,215,255,.65))"
        : `linear-gradient(155deg, ${g.rim} 0%, ${g.rimLow} 38%, ${g.edge} 60%, ${g.cool} 84%, ${g.warm} 100%)`

    const draw = (stroke: string, key: string) => (
        <g key={key} fill="none" stroke={stroke} strokeWidth={line && size < 16 ? 2 : S.stroke} strokeLinecap="round" strokeLinejoin="round">
            {parts.map((p, i) => typeof p === "string" ? <path key={i} d={p} /> : p.fill ? <path key={i} d={p.d} fill={stroke} stroke="none" /> : <path key={i} d={p.d} strokeWidth={p.w} />)}
        </g>
    )
    const plain = line && tone === "neutral" && !st.active
    const hi = vivid ? "#FFFFFF" : plain ? INK[theme] : tt.hi, lo = vivid ? "#EAF3FF" : plain ? INK[theme] : tt.lo
    const depthColor = vivid ? "rgba(0,60,160,.75)" : g.depth, dy = (24 / sym) * (vivid ? 1.2 : 1) * Math.max(0.75, Math.min(k, 1.6))

    const content: Record<Layer, React.ReactNode> = {
        shadow: <div style={{ ...fill, boxShadow: shadow, transition: "box-shadow .25s" }} />,
        shell: <div style={{ ...fill, padding: rimW, background: rim, WebkitMask: "linear-gradient(#000 0 0) content-box, linear-gradient(#000 0 0)", WebkitMaskComposite: "xor", maskComposite: "exclude" }} />,
        frost: <div style={{ ...fill, background: base }} />,
        refraction: small ? null : <div style={{ ...fill, overflow: "hidden" }}><Shift x={px} y={py} by={depthOf.refraction} on={parallax && !reduced}>
            <div style={{ position: "absolute", inset: 0, opacity: st.active ? 1 : vivid ? 0.8 : 0.62, background: `radial-gradient(46% 30% at 66% 86%, ${vivid ? "rgba(255,255,255,.38)" : tt.glow}, transparent), radial-gradient(70% 40% at 50% 100%, ${vivid ? "rgba(255,255,255,.18)" : tt.tint}, transparent)` }} /></Shift></div>,
        symbol: <Shift x={px} y={py} by={depthOf.symbol} on={parallax && !reduced}><svg width={sym} height={sym} viewBox="0 0 24 24" style={{ position: "absolute", left: (size - sym) / 2, top: (size - sym) / 2, overflow: "visible" }} aria-hidden>
            <defs><linearGradient id={id} gradientUnits="userSpaceOnUse" x1="12" y1="3" x2="12" y2="21"><stop offset="0" stopColor={hi} /><stop offset="1" stopColor={lo} /></linearGradient></defs>
            {sym > 13 && <g transform={`translate(0 ${dy})`}>{draw(depthColor, "d")}</g>}
            {draw(`url(#${id})`, "f")}
        </svg></Shift>,
        specular: <div style={{ ...fill, overflow: "hidden", opacity: small ? 0.6 : st.hover || st.active ? 1 : 0.82, transition: "opacity .3s" }}><Shift x={px} y={py} by={depthOf.specular} on={parallax && !reduced}>
            <div style={{ position: "absolute", inset: 0, background: `${small ? "" : `radial-gradient(16% 10% at 28% 19%, ${g.spec}, transparent), `}radial-gradient(120% 62% at 32% -12%, ${g.spec}, transparent 58%)` }} /></Shift></div>,
    }
    const layers = (line ? (["symbol"] as Layer[]) : ORDER).filter(show)
    const scale = st.down ? (line ? __GLYPH_SCALE__ : __TILE_SCALE__) : st.hover ? 1.045 : 1
    return (
        <motion.div
            role={label ? "img" : undefined} aria-label={label || undefined} aria-hidden={label ? undefined : true}
            onHoverStart={() => setHover(true)} onHoverEnd={() => { setHover(false); setDown(false); px.set(0); py.set(0) }}
            onTapStart={() => setDown(true)} onTap={() => setDown(false)} onTapCancel={() => setDown(false)}
            onFocus={() => setFocus(true)} onBlur={() => setFocus(false)}
            onPointerMove={(e) => { const b = e.currentTarget.getBoundingClientRect(); px.set(((e.clientX - b.left) / b.width - 0.5) * 2); py.set(((e.clientY - b.top) / b.height - 0.5) * 2) }}
            animate={reduced ? { opacity: st.down ? 0.75 : 1 } : { scale, y: st.hover && !st.down ? -1.5 : 0 }}
            transition={reduced ? CALM : st.down ? PRESS : RELEASE}
            style={{ ...style, position: "relative", width: size, height: size, flex: "none", perspective: spread ? size * 8 : undefined }}
        >
            <div style={{ position: "absolute", inset: 0, transformStyle: "preserve-3d", transform: spread ? "rotateX(56deg) rotateZ(-42deg)" : undefined }}>
                {layers.map((l) => {
                    const z = ORDER.indexOf(l) - 2.5
                    return <div key={l} style={{ position: "absolute", inset: 0, transform: spread ? `translateZ(${z * spread * size}px)` : undefined }}>
                        {spread > 0 && l !== "shadow" && <div style={{ ...fill, boxShadow: `inset 0 0 0 1px ${theme === "dark" ? "rgba(255,255,255,.16)" : "rgba(20,40,90,.14)"}` }} />}
                        {content[l]}
                    </div>
                })}
            </div>
            {/* chọn bằng phím: quầng sáng mềm bên ngoài, một đường rõ bên trong; cùng số đo với focusRing trong ứng dụng */}
            <div style={{ ...fill, borderRadius: line ? 8 : r, pointerEvents: "none", opacity: st.focus ? 1 : 0, transition: "opacity .3s", boxShadow: `0 0 0 4px ${tt.glow}, 0 0 16px 2px ${tt.glow}` }}>
                <div style={{ position: "absolute", inset: 1.75, borderRadius: Math.max(0, (line ? 8 : r) - 1.75), boxShadow: `inset 0 0 0 2.5px ${FOCUS[theme].line}, inset 0 0 0 3.75px ${FOCUS[theme].gap}` }} />
            </div>
        </motion.div>
    )
}

/** Dịch nhẹ một lớp theo con trỏ để thấy độ sâu; đứng yên khi người dùng tắt chuyển động. */
function Shift({ x, y, by, on, children }: { x: any; y: any; by: number; on: boolean; children: React.ReactNode }) {
    const tx = useTransform(x, (v: number) => (on ? v * by : 0)), ty = useTransform(y, (v: number) => (on ? v * by * 0.75 : 0))
    return <motion.div style={{ position: "absolute", inset: 0, x: tx, y: ty }}>{children}</motion.div>
}

addPropertyControls(ScaiGlassIcon, {
    glyph: { type: ControlType.Enum, title: "Icon", defaultValue: "camera", options: Object.keys(GLYPHS), optionTitles: Object.values(GLYPHS).map((v) => v[0]) },
    shape: { type: ControlType.Enum, title: "Kiểu", defaultValue: "tile", options: ["tile", "round", "vivid", "line"], optionTitles: ["Ô kính", "Tròn", "Nhấn xanh", "Chỉ nét"] },
    tone: { type: ControlType.Enum, title: "Tông", defaultValue: "blue", options: ["blue", "teal", "green", "orange", "red", "violet", "neutral"], optionTitles: ["Xanh dương", "Xanh ngọc", "Xanh lá", "Cam", "Đỏ", "Tím", "Trung tính"], hidden: (p) => p.shape === "vivid" },
    size: { type: ControlType.Number, title: "Cỡ", defaultValue: 56, min: 12, max: 320, step: 1 },
    theme: { type: ControlType.Enum, title: "Nền", defaultValue: "dark", options: ["dark", "light"], optionTitles: ["Tối", "Sáng"], displaySegmentedControl: true },
    state: { type: ControlType.Enum, title: "Trạng thái", defaultValue: "auto", options: ["auto", "rest", "hover", "pressed", "focus", "active"], optionTitles: ["Tự động", "Nghỉ", "Rê chuột", "Nhấn", "Chọn bằng phím", "Đang bật"] },
    spread: { type: ControlType.Number, title: "Tách lớp", defaultValue: 0, min: 0, max: 0.6, step: 0.01 },
    layer: { type: ControlType.Enum, title: "Lớp", defaultValue: "all", options: ["all", ...ORDER], optionTitles: ["Tất cả", "Bóng nền", "Vỏ kính", "Kính mờ", "Khúc xạ", "Biểu tượng", "Điểm sáng"] },
    parallax: { type: ControlType.Boolean, title: "Độ sâu", defaultValue: true },
    onPicture: { type: ControlType.Boolean, title: "Trên hình", defaultValue: false, description: "Thêm lớp kính tối để icon hiện rõ trên ảnh sáng." },
    label: { type: ControlType.String, title: "Nhãn đọc", defaultValue: "", placeholder: "Để trống nếu nút đã có chữ" },
})
