// Contrast of text colours on the surfaces they are used on (WCAG 2.x ratio). Run: node tools/design/contrast.mjs
import { COLORS, TONES, GLASS, PICTURE, LENS, parse } from './tokens.mjs'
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
  // the chosen part of a segmented control (the lens at the height of its label) and a chosen chip, in the middle of each glow
  const between = (a, b, k) => ({ ...['r', 'g', 'b'].reduce((o, x) => ({ ...o, [x]: c(a)[x] * (1 - k) + c(b)[x] * k }), {}), a: 1 })
  const all = [over(c('glowBlue'), between('bgTop', 'bgMid', .33)), over(c('glowCyan'), c('bgMid')), over(c('glowWarm'), between('bgMid', 'bgEnd', .76))].concat(walls)
  const sunk = all.map((w) => over(c('well'), over(c('fillTop'), w))), lens = i ? { r: 255, g: 255, b: 255, a: (LENS[0] + LENS[1]) / 2 } : c('solid')
  const lit = { lens: sunk.map((s) => over(lens, s)), chip: all.flatMap((w) => [w, over(c('fillTop'), w)]).map((s) => over(c('accentSoft'), s)) }
  const row = Object.entries(lit).map(([n, l]) => [n, Math.min(...l.map((s) => ratio(c('accentLit'), s)))]); if (Math.min(...row.map((r) => r[1])) < 4.5) bad++
  console.log(theme.padEnd(6), 'chosen ', row.map(([n, r]) => `${n} ${r.toFixed(2)}`).join('   '), Math.min(...row.map((r) => r[1])) < 4.5 ? '  < 4.5' : '')
  // white label on the blue button: measured at the height of the text (35 % to 65 % of the gradient)
  const at = (k) => ({ ...['r', 'g', 'b'].reduce((o, x) => ({ ...o, [x]: c('accentHi')[x] * (1 - k) + c('accentLo')[x] * k }), {}), a: 1 })
  const b = [.35, .65].map((k) => ratio(c('onAccent'), at(k))); if (Math.min(...b) < 4.5) bad++
  console.log(theme.padEnd(6), 'button ', b.map((r) => r.toFixed(2)).join(' to '))
}
// on a picture, in the worst case a white sky: text on the dark glass, and the symbol of a round button at three heights
const dark = (n) => parse(COLORS[n][1]), mix = (a, b, k) => Object.fromEntries(['r', 'g', 'b', 'a'].map((n) => [n, a[n] + (b[n] - a[n]) * k])), sky = parse('#FFFFFF')
for (const n of ['strip', 'plain']) {
  const s = over({ ...dark('picture'), a: PICTURE[n] }, sky), row = ['ink', 'ink2', 'ink3', 'accent', 'good', 'warn', 'bad', 'info'].map((t) => [t, ratio(over(dark(t), s), s)])
  const min = Math.min(...row.map((r) => r[1])); if (min < 4.5) bad++
  console.log('sky   ', n.padEnd(7), row.map(([t, r]) => `${t} ${r.toFixed(2)}`).join('   '), min < 4.5 ? '  < 4.5' : '')
}
const lit = Object.entries(TONES).map(([n, t]) => {
  const [hi, lo, tint, glow] = ['hi', 'lo', 'tint', 'glow'].map((k) => parse(t[k][1])), [top, low] = ['bodyHi', 'bodyLo'].map((k) => parse(GLASS[k][1]))
  return [n, Math.min(...[.25, .5, .75].map((y) => {
    let s = over(mix(top, low, Math.min(1, y / .62)), over(tint, over({ ...dark('picture'), a: PICTURE.plain }, sky)))
    if (n !== 'neutral') s = over({ ...glow, a: glow.a * .4 }, s) // these tones appear when the button is on and lit from inside
    return ratio(mix(hi, lo, y), s)
  }))]
})
if (Math.min(...lit.map((r) => r[1])) < 3) bad++
console.log('sky   ', 'button ', lit.map(([n, r]) => `${n} ${r.toFixed(2)}`).join('   '), '(symbols: at least 3)')
if (process.argv.includes('--strict') && bad) process.exit(1)
