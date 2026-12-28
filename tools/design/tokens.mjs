// SCAI design tokens: the single source for the app (Kotlin), the Framer boards and the documentation.
// Colours are written "#RRGGBB" or "#RRGGBB/alpha" and always as [light, dark].

export const COLORS = {
  // wallpaper: one still gradient with three soft glows
  bgTop: ['#E8F0FF', '#060A16'], bgMid: ['#F4F6FF', '#090F22'], bgEnd: ['#FFF4ED', '#0C1532'],
  glowBlue: ['#2F86FF/.20', '#1F5BFF/.46'], glowCyan: ['#14B8CE/.16', '#12B3C8/.28'], glowWarm: ['#FF8F66/.18', '#FF7A59/.16'],
  // text
  ink: ['#0B1220', '#F2F5FF'], ink2: ['#0B1220/.70', '#F2F5FF/.78'], ink3: ['#0B1220/.63', '#F2F5FF/.70'],
  // accents
  accent: ['#0057CE', '#8CC8FF'], accentHi: ['#1F7DF6', '#1F7DF6'], accentLo: ['#0056DA', '#0056DA'], onAccent: ['#FFFFFF', '#FFFFFF'],
  // letters of what is chosen: they lie on the bright lens or on the blue tint
  accentLit: ['#004DB8', '#E8F3FF'],
  accentSoft: ['#0A7BFF/.13', '#3D9BFF/.22'], headA: ['#0A6CFF', '#5AB0FF'], headB: ['#14A9D6', '#5FE0E8'],
  // states
  good: ['#0A6B33', '#45DE78'], warn: ['#8E4700', '#FFB84D'], bad: ['#B81F17', '#FFADA7'], info: ['#04667A', '#62D6E8'],
  rec: ['#E5342A', '#FF453A'], recDeep: ['#B3261E', '#B3261E'], tally: ['#FF453A', '#FF453A'],
  // glass
  fill: ['#FFFFFF/.72', '#FFFFFF/.075'], fillTop: ['#FFFFFF/.92', '#FFFFFF/.115'], fillStrong: ['#FFFFFF/.86', '#FFFFFF/.15'],
  well: ['#E4E7EE/.55', '#FFFFFF/.065'], bar: ['#F7F9FF/.80', '#0E1732/.72'], solid: ['#FFFFFF', '#141C38'],
  rim: ['#FFFFFF/.95', '#FFFFFF/.26'], rimLow: ['#0B1220/.06', '#FFFFFF/.06'], hair: ['#0B1220/.08', '#FFFFFF/.085'],
  shade: ['#142C64/.16', '#000000/.42'], scrim: ['#0B1220/.34', '#02040A/.62'],
  // glass that lies on a picture is dark in both appearances; PICTURE says how dense
  picture: ['#0A0E1A', '#0A0E1A'],
}

/** Icon tones: symbol gradient (hi to lo), body tint and inner glow. [light, dark] */
export const TONES = {
  blue: { hi: ['#4DA8FF', '#B0D8FF'], lo: ['#0056D2', '#2E93FF'], tint: ['#007AFF/.13', '#0A84FF/.15'], glow: ['#007AFF/.42', '#0A84FF/.46'] },
  teal: { hi: ['#30C3D4', '#ACF1F9'], lo: ['#04758A', '#3CC4D6'], tint: ['#00AABE/.14', '#4FD3E3/.12'], glow: ['#00AABE/.42', '#4FD3E3/.38'] },
  green: { hi: ['#3BCB75', '#A2F2B9'], lo: ['#0C7538', '#2DC653'], tint: ['#1FA855/.14', '#30D158/.12'], glow: ['#1FA855/.42', '#30D158/.38'] },
  orange: { hi: ['#FFB14A', '#FFDDA8'], lo: ['#BC5A00', '#FF9F0A'], tint: ['#FF9500/.15', '#FF9F0A/.12'], glow: ['#FF9500/.45', '#FF9F0A/.38'] },
  red: { hi: ['#FF7A70', '#FFBDB8'], lo: ['#BE241B', '#FF5A50'], tint: ['#FF3B30/.12', '#FF453A/.12'], glow: ['#FF3B30/.40', '#FF453A/.40'] },
  violet: { hi: ['#AF8AFF', '#E2D0FF'], lo: ['#582BC0', '#B288FF'], tint: ['#7A4BD6/.13', '#BF5AF2/.13'], glow: ['#7A4BD6/.40', '#BF5AF2/.38'] },
  neutral: { hi: ['#78829A', '#F2F5FF'], lo: ['#283040', '#9AA3B8'], tint: ['#0B1220/.06', '#FFFFFF/.07'], glow: ['#3C5078/.28', '#A0B4DC/.28'] },
}

/** The glass itself. Light always comes from the top left. [light, dark] */
export const GLASS = {
  bodyHi: ['#FFFFFF/.88', '#FFFFFF/.18'], bodyLo: ['#FFFFFF/.42', '#FFFFFF/.045'],
  rim: ['#FFFFFF/.98', '#FFFFFF/.46'], rimLow: ['#FFFFFF/.42', '#FFFFFF/.10'], edge: ['#14285A/.12', '#FFFFFF/.09'],
  warm: ['#FF96BE/.30', '#FF96C8/.20'], cool: ['#50BEFF/.36', '#6EC8FF/.30'],
  shadow1: ['#142C64/.10', '#000000/.32'], shadow2: ['#142C64/.13', '#000000/.34'], shadow3: ['#142C64/.18', '#000000/.46'],
  spec: ['#FFFFFF/.80', '#FFFFFF/.40'], caustic: [.46, .44], depth: ['#0B1220/.20', '#000000/.52'],
}

/**
 * Density of the dark glass over a picture. strip: read-outs with a blur behind them, plain: read-outs without blur, round buttons and
 * labels, panel and panelPlain: panels with controls. Low enough to see the picture, high enough to read over a white sky (contrast.mjs).
 */
export const PICTURE = { strip: .74, plain: .84, panel: .82, panelPlain: .93 }

/** The chosen part of a segmented control in the dark appearance: white glass, from top to bottom. It lies on a card and carries letters. */
export const LENS = [.17, .09]

/** Numbers shared by the Kotlin and Framer drawings (fractions of the tile size unless noted). */
export const SHAPE = { corner: .3, symbol: .56, logo: .74, stroke: 1.75, plainBelow: 34 }

export const RADII = { tile: 12, control: 16, card: 24, hero: 28, pill: 999 }

/** Motion: springs as [damping ratio, stiffness], tweens as [ms, x1, y1, x2, y2]. Framer springs are derived with mass 1. */
export const MOTION = {
  spring: { release: [.60, 525], lens: [.74, 420], panel: [.86, 380], value: [.80, 700] },
  tween: { press: [110, 0, 0, .58, 1], settle: [300, .22, 1, .36, 1], calm: [200, .22, 1, .36, 1], rise: [560, .16, 1, .3, 1], theme: [450, .4, 0, .2, 1] },
  scale: { tile: .92, glyph: .88, button: .97, card: .985 }, stagger: 45, rise: 12,
}

/** Type scale in sp: [size, weight, line height, letter spacing em]. */
export const TYPE = {
  hero: [31, 700, 37, -.026], display: [28, 700, 34, -.024], title: [20, 600, 26, -.014], headline: [16, 600, 22, -.008],
  body: [15, 400, 21.5, -.004], caption: [13, 400, 18.5, 0], label: [11.5, 600, 15, .005], value: [17, 600, 22, -.01], mono: [12.5, 500, 17, 0],
}

export const parse = (v) => {
  const [hex, a = '1'] = String(v).split('/')
  return { r: parseInt(hex.slice(1, 3), 16), g: parseInt(hex.slice(3, 5), 16), b: parseInt(hex.slice(5, 7), 16), a: +a }
}
export const css = (v) => { const c = parse(v); return c.a === 1 ? `rgb(${c.r}, ${c.g}, ${c.b})` : `rgba(${c.r}, ${c.g}, ${c.b}, ${c.a})` }
export const argb = (v) => { const c = parse(v), h = (n) => Math.round(n).toString(16).toUpperCase().padStart(2, '0'); return `0x${h(c.a * 255)}${h(c.r)}${h(c.g)}${h(c.b)}` }
