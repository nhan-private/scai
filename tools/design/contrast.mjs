// Contrast of text colours on the surfaces they are used on (WCAG 2.x ratio). Run: node tools/design/contrast.mjs
import { COLORS, parse } from './tokens.mjs'
const lin = (c) => { c /= 255; return c <= .04045 ? c / 12.92 : ((c + .055) / 1.055) ** 2.4 }
const lum = (c) => .2126 * lin(c.r) + .7152 * lin(c.g) + .0722 * lin(c.b)
const over = (top, under) => { const m = (k) => top[k] * top.a + under[k] * (1 - top.a); return { r: m('r'), g: m('g'), b: m('b'), a: 1 } }
export const ratio = (a, b) => { const [x, y] = [lum(a), lum(b)].sort((p, q) => q - p); return (x + .05) / (y + .05) }
let bad = 0
for (const [i, theme] of [[0, 'light'], [1, 'dark']]) {
  const c = (n) => parse(COLORS[n][i])
  // the least favourable place on the wallpaper is under a glow
  const walls = ['bgTop', 'bgMid', 'bgEnd'].map(c).flatMap((w) => [w, over({ ...c('glowBlue'), a: c('glowBlue').a * .6 }, w)])
  const surfaces = { wallpaper: walls, card: walls.map((w) => over(c('fillTop'), w)), chip: walls.map((w) => over(c('fillStrong'), w)), well: walls.map((w) => over(c('well'), over(c('fillTop'), w))) }
  for (const t of ['ink', 'ink2', 'ink3', 'accent', 'good', 'warn', 'bad', 'info']) {
    const row = Object.entries(surfaces).map(([n, l]) => [n, Math.min(...l.map((s) => ratio(over(c(t), s), s)))])
    const min = Math.min(...row.map((r) => r[1])); if (min < 4.5) bad++
    console.log(theme.padEnd(6), t.padEnd(7), row.map(([n, r]) => `${n} ${r.toFixed(2)}`).join('   '), min < 4.5 ? '  < 4.5' : '')
  }
  // white label on the blue button: measured at the height of the text (35 % to 65 % of the gradient)
  const at = (k) => ({ ...['r', 'g', 'b'].reduce((o, x) => ({ ...o, [x]: c('accentHi')[x] * (1 - k) + c('accentLo')[x] * k }), {}), a: 1 })
  const b = [.35, .65].map((k) => ratio(c('onAccent'), at(k))); if (Math.min(...b) < 4.5) bad++
  console.log(theme.padEnd(6), 'button ', b.map((r) => r.toFixed(2)).join(' to '))
}
if (process.argv.includes('--strict') && bad) process.exit(1)
