// Building blocks of the Framer boards. A node is { t: type, n: name, p: props, c: children }:
// F = frame, T = text, S = svg, I = SCAI glass icon. "@dark.ink" is replaced by the colour style of that name.
import { COLORS, LENS, TYPE, css } from '../tokens.mjs'

export const F = (name, p = {}, ...kids) => ({ t: 'F', n: name, p, c: kids.flat(9).filter(Boolean) })
export const S = (name, svg, w, h, p = {}) => ({ t: 'S', n: name, p: { svg, intrinsicWidth: w, intrinsicHeight: h, width: `${w}px`, height: `${h}px`, ...p }, c: [] })
export const I = (glyph, o = {}, p = {}) => ({ t: 'I', n: `Icon ${glyph}`, p: { ...p, controls: { glyph, state: 'rest', parallax: false, ...o } }, c: [] })
export const T = (text, style, color, p = {}) => {
  const [size, weight, line, track] = TYPE[style]
  return { t: 'T', n: text.replace(/\s+/g, ' ').slice(0, 36), p: { text, fontName: 'Inter', fontWeight: weight, fontSize: `${size}px`, lineHeight: `${line}px`, letterSpacing: `${track}em`, textColor: color, width: 'auto', ...p }, c: [] }
}
/** Picture that fills a plain (non-stack) frame. */
export const Pic = (w, h, v) => S('Cảnh', scene(w, h, v), w, h, { position: 'absolute', left: '0px', top: '0px' })
const spaced = (p) => { const q = { ...p }; if (String(q.stackDistribution).startsWith('space')) delete q.gap; return q }
export const V = (name, p, ...kids) => F(name, spaced({ layout: 'stack', stackDirection: 'vertical', stackAlignment: 'start', width: '1fr', height: 'auto', gap: '0px', ...p }), kids)
export const H = (name, p, ...kids) => F(name, spaced({ layout: 'stack', stackDirection: 'horizontal', stackAlignment: 'center', width: '1fr', height: 'auto', gap: '0px', ...p }), kids)
export const abs = (left, top, w, h, p = {}) => ({ position: 'absolute', left: `${left}px`, top: `${top}px`, width: `${w}px`, height: `${h}px`, ...p })

/** Landscape scene for picture areas: sky, sun, ridges. Own drawing, five colour variations. */
export const scene = (w, h, v = 0) => {
  const P = [['#2B4C86', '#F0A36B', '#FFE3B0', '#35466B', '#1C2742', '#0C1220'], ['#0F2B46', '#3E8FA8', '#CFF3EE', '#1E5563', '#12333F', '#081820'], ['#3A2A5E', '#D9789B', '#FFD6C2', '#54386F', '#2C1F45', '#130D22'], ['#5B7FA6', '#CFE0EC', '#FFFFFF', '#6F8FA3', '#3F5C6E', '#1E3240'], ['#1A1F2E', '#8A5A3C', '#FFC98A', '#3B2F33', '#211B22', '#0D0B10']][v % 5]
  const y = (k) => (h * k).toFixed(1), x = (k) => (w * k).toFixed(1)
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}" viewBox="0 0 ${w} ${h}"><defs><linearGradient id="a" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${P[0]}"/><stop offset=".72" stop-color="${P[1]}"/></linearGradient><radialGradient id="b"><stop offset="0" stop-color="${P[2]}"/><stop offset=".22" stop-color="${P[2]}" stop-opacity=".85"/><stop offset="1" stop-color="${P[2]}" stop-opacity="0"/></radialGradient></defs><rect width="${w}" height="${h}" fill="url(#a)"/><circle cx="${x(.68)}" cy="${y(.46)}" r="${(h * .34).toFixed(1)}" fill="url(#b)"/><path d="M0 ${y(.66)}L${x(.16)} ${y(.5)}L${x(.29)} ${y(.62)}L${x(.45)} ${y(.44)}L${x(.62)} ${y(.63)}L${x(.8)} ${y(.52)}L${w} ${y(.64)}V${h}H0Z" fill="${P[3]}"/><path d="M0 ${y(.78)}L${x(.2)} ${y(.66)}L${x(.4)} ${y(.79)}L${x(.58)} ${y(.69)}L${x(.8)} ${y(.8)}L${w} ${y(.7)}V${h}H0Z" fill="${P[4]}"/><path d="M0 ${y(.9)}C${x(.3)} ${y(.8)} ${x(.6)} ${y(.96)} ${w} ${y(.85)}V${h}H0Z" fill="${P[5]}"/></svg>`
}

export function kit(theme) {
  const d = theme === 'dark', i = d ? 1 : 0
  const c = (n) => `@${theme}.${n}`, raw = (n) => css(COLORS[n][i])
  const lift = (y, blur, spread = -18) => `0px ${y}px ${blur}px ${spread}px ${raw('shade')}`
  const topLight = `inset 0px 1px 0px 0px ${d ? 'rgba(255, 255, 255, 0.17)' : 'rgba(255, 255, 255, 0.95)'}`
  const line = d ? 'rgba(255, 255, 255, 0.10)' : 'rgba(255, 255, 255, 0.90)'
  const glass = `linear-gradient(180deg, ${raw('fillTop')} 0%, ${raw('fill')} 100%)`
  const icon = (g, o = {}, p) => I(g, { theme, ...o }, p)
  const k = { theme, c, raw, glass, line, lift, topLight, icon }

  k.line16 = (g, size = 20, tone = 'neutral', p) => I(g, { theme, shape: 'line', tone, size }, p)
  k.card = (name, p, ...kids) => V(name, { padding: '16px', gap: '12px', radius: '24px', fill: glass, border: `1px solid ${line}`, boxShadows: [topLight, lift(20, 40)], ...p }, kids)
  k.wall = (w, h) => [
    F('Quầng xanh', { ...abs(-w * .35, -h * .16, w * 1.25, h * .62), fill: `radial-gradient(50% 50% at 50% 50%, ${raw('glowBlue')} 0%, rgba(31, 91, 255, 0) 100%)` }),
    F('Quầng ngọc', { ...abs(w * .42, h * .22, w * .95, h * .5), fill: `radial-gradient(50% 50% at 50% 50%, ${raw('glowCyan')} 0%, rgba(18, 179, 200, 0) 100%)` }),
    F('Quầng ấm', { ...abs(-w * .3, h * .62, w * 1.1, h * .5), fill: `radial-gradient(50% 50% at 50% 50%, ${raw('glowWarm')} 0%, rgba(255, 122, 89, 0) 100%)` }),
  ]
  k.wallFill = `linear-gradient(165deg, ${raw('bgTop')} 0%, ${raw('bgMid')} 46%, ${raw('bgEnd')} 100%)`
  k.status = (w = 390, col = c('ink')) => H('Thanh trạng thái', { ...abs(0, 0, w, 40), padding: '0px 24px 0px 24px', stackDistribution: 'space-between', zIndex: 5 },
    T('10:24', 'label', col, { fontSize: '13px' }), H('Sóng và pin', { width: 'auto', gap: '6px' }, I('wifi', { theme, shape: 'line', tone: 'neutral', size: 15 }), I('battery', { theme, shape: 'line', tone: 'neutral', size: 18 })))
  k.phone = (name, kids, { bg = 'wall', w = 390, h = 844, radius = 44 } = {}) => F(name, { width: `${w}px`, height: `${h}px`, radius: `${radius}px`, overflow: 'clip', fill: bg === 'wall' ? k.wallFill : bg, border: `1px solid ${d ? 'rgba(255, 255, 255, 0.14)' : 'rgba(11, 18, 32, 0.10)'}`, boxShadows: [`0px 40px 80px -40px ${d ? 'rgba(0, 0, 0, 0.7)' : 'rgba(20, 44, 100, 0.30)'}`] }, bg === 'wall' ? k.wall(w, h) : null, kids)
  k.body = (kids, p = {}) => V('Nội dung', { ...abs(16, 48, 358, 780), height: 'auto', gap: '14px', ...p }, kids)

  k.roundBtn = (g, o = {}, size = 40) => I(g, { theme, shape: 'round', tone: 'neutral', size, ...o })
  k.topBar = (sub, right = ['theme', 'book']) => H('Đầu trang', { gap: '11px' }, icon('logo', { shape: 'vivid', size: 42 }),
    V('Tên app', { gap: '0px' }, T('SCAI', 'title', c('ink')), T(sub, 'caption', c('ink3'), { fontSize: '12.5px', lineHeight: '16px' })), H('Nút phải', { width: 'auto', gap: '8px' }, right.map((g) => k.roundBtn(g))))
  k.title = (text, right = []) => H('Đầu trang', { stackDistribution: 'space-between', padding: '2px 0px 0px 2px' }, T(text, 'display', c('ink')), right.length > 0 && H('Nút phải', { width: 'auto', gap: '8px' }, right.map((g) => k.roundBtn(g))))
  k.section = (text, right) => H('Tiêu đề nhóm', { stackDistribution: 'space-between', padding: '6px 2px 0px 4px', height: right ? '38px' : 'auto' }, T(text, 'headline', c('ink')), right)
  k.primary = (g, text, p = {}) => H('Nút chính', { height: '52px', radius: '999px', stackDistribution: 'center', gap: '10px', fill: `linear-gradient(180deg, ${raw('accentHi')} 0%, ${raw('accentLo')} 100%)`, boxShadows: ['inset 0px 1px 0px 0px rgba(255, 255, 255, 0.38)', '0px 12px 24px -10px rgba(0, 98, 230, 0.6)'], ...p }, g && I(g, { theme: 'dark', shape: 'line', tone: 'neutral', size: 21 }), T(text, 'headline', c('onAccent')))
  k.plain = (g, text, p = {}) => H('Nút phụ', { height: '44px', stackDistribution: 'center', gap: '9px', ...p }, g && k.line16(g, 20), T(text, 'headline', c('ink')))
  k.soft = (g, text, p = {}) => H('Nút kính', { width: 'auto', height: '40px', radius: '999px', padding: '0px 16px 0px 14px', stackDistribution: 'center', gap: '7px', fill: c('fillStrong'), border: `1px solid ${line}`, ...p }, g && k.line16(g, 18), T(text, 'headline', c('ink'), { fontSize: '14.5px' }))
  k.segment = (options, on, p = {}) => H('Thanh chọn', { height: '46px', radius: '999px', padding: '4px', gap: '2px', fill: c('well'), border: `1px solid ${d ? 'rgba(255, 255, 255, 0.07)' : 'rgba(11, 18, 32, 0.05)'}`, ...p },
    options.map((o, n) => H(`Mục ${o}`, { height: '1fr', radius: '999px', stackDistribution: 'center', ...(n === on ? { fill: d ? `linear-gradient(180deg, rgba(255, 255, 255, ${LENS[0]}) 0%, rgba(255, 255, 255, ${LENS[1]}) 100%)` : c('solid'), boxShadows: [topLight, `0px 4px 12px -4px ${raw('shade')}`] } : {}) }, T(o, 'headline', n === on ? c('accentLit') : c('ink2'), { fontSize: '14px', fontWeight: n === on ? 600 : 500 }))))
  k.chip = (text, on, g) => H(`Lựa chọn ${text}`, { width: 'auto', height: '34px', radius: '999px', padding: g ? '0px 13px 0px 10px' : '0px 13px 0px 13px', gap: '6px', fill: on ? c('accentSoft') : c('well'), border: `1px solid ${on ? (d ? 'rgba(90, 174, 255, 0.55)' : 'rgba(0, 98, 230, 0.35)') : d ? 'rgba(255, 255, 255, 0.07)' : 'rgba(11, 18, 32, 0.06)'}` }, g && k.line16(g, 16, on ? 'blue' : 'neutral'), T(text, 'caption', on ? c('accentLit') : c('ink'), { fontWeight: on ? 600 : 500 }))
  k.chips = (list, p = {}) => H('Hàng lựa chọn', { gap: '8px', ...p }, list)
  k.pill = (text, tone = 'ink2') => H(`Trạng thái ${text}`, { width: 'auto', height: '26px', radius: '999px', padding: '0px 10px 0px 9px', gap: '6px', fill: c('well') }, F('Chấm', { width: '7px', height: '7px', radius: '999px', fill: c(tone) }), T(text, 'label', c(tone), { fontSize: '12px' }))
  k.toggle = (on) => F(on ? 'Công tắc bật' : 'Công tắc tắt', { width: '50px', height: '30px', radius: '999px', fill: on ? `linear-gradient(180deg, ${raw('accentHi')} 0%, ${raw('accentLo')} 100%)` : d ? 'rgba(255, 255, 255, 0.16)' : 'rgba(11, 18, 32, 0.14)', boxShadows: ['inset 0px 1px 3px 0px rgba(0, 0, 0, 0.22)'] }, F('Núm', { ...abs(on ? 22 : 2, 2, 26, 26), radius: '999px', fill: 'linear-gradient(180deg, #FFFFFF 0%, #E9EEFA 100%)', boxShadows: ['0px 2px 6px 0px rgba(4, 12, 34, 0.35)'] }))
  k.slider = (part, w = 326) => F('Thanh kéo', { width: '1fr', height: '30px' }, F('Rãnh', { ...abs(0, 12, w, 6), radius: '999px', fill: d ? 'rgba(255, 255, 255, 0.14)' : 'rgba(11, 18, 32, 0.12)' }), F('Phần đã chọn', { ...abs(0, 12, w * part, 6), radius: '999px', fill: `linear-gradient(90deg, ${raw('accentLo')} 0%, ${raw('accentHi')} 100%)` }), F('Núm', { ...abs(w * part - 14, 1, 28, 28), radius: '999px', fill: 'linear-gradient(180deg, #FFFFFF 0%, #E9EEFA 100%)', boxShadows: ['0px 3px 10px 0px rgba(4, 12, 34, 0.40)'] }))
  k.row = (g, tone, title, sub, end = 'chevron', first = false) => V(`Dòng ${title}`, {}, !first && F('Vạch chia', { width: '1fr', height: '1px', fill: c('hair') }),
    H('Nội dung dòng', { gap: '13px', padding: '11px 0px 11px 0px' }, icon(g, { tone, size: 40 }), V('Chữ', { gap: '1px' }, T(title, 'headline', c('ink'), { width: '1fr' }), sub && T(sub, 'caption', c('ink2'), { width: '1fr' })), end === 'chevron' ? k.line16('chevron-right', 18) : end))
  k.stat = (g, tone, value, label) => V(`Số liệu ${label}`, { padding: '14px', gap: '10px', radius: '22px', fill: glass, border: `1px solid ${line}`, boxShadows: [topLight, lift(16, 30)] }, icon(g, { tone, size: 36, shape: 'round' }), V('Số', { gap: '0px' }, T(value, 'title', c('ink')), T(label, 'caption', c('ink3'))))
  k.search = (hint) => H('Ô tìm kiếm', { height: '46px', radius: '16px', padding: '0px 14px 0px 14px', gap: '10px', fill: c('well'), border: `1px solid ${d ? 'rgba(255, 255, 255, 0.07)' : 'rgba(11, 18, 32, 0.05)'}` }, k.line16('search', 19), T(hint, 'body', c('ink3')))

  const TABS = [['monitor', 'Live View'], ['sliders', 'Điều khiển'], ['camera', 'Chụp'], ['library', 'Thư viện'], ['connect', 'Kết nối'], ['settings', 'Cài đặt']]
  k.tabBar = (on, linked = false, p = {}) => H('Thanh tab', { ...abs(12, 760, 366, 66), radius: '33px', padding: '5px', zIndex: 4, fill: c('bar'), backgroundBlur: '22px', border: `1px solid ${d ? 'rgba(255, 255, 255, 0.13)' : 'rgba(255, 255, 255, 0.95)'}`, boxShadows: [topLight, `0px 18px 36px -14px ${d ? 'rgba(0, 0, 0, 0.75)' : 'rgba(20, 44, 100, 0.34)'}`], ...p },
    TABS.map(([g, t], n) => V(`Tab ${t}`, { height: '1fr', radius: '28px', stackAlignment: 'center', stackDistribution: 'center', gap: '3px', ...(n === on ? { fill: d ? 'linear-gradient(180deg, rgba(255, 255, 255, 0.26) 0%, rgba(255, 255, 255, 0.12) 100%)' : c('solid'), boxShadows: [topLight, `0px 6px 14px -6px ${raw('shade')}`] } : {}) },
      k.line16(g, 23, n === on ? 'blue' : 'neutral'), T(t, 'label', n === on ? c('accent') : c('ink2'), { fontSize: '10.5px', lineHeight: '13px', fontWeight: n === on ? 600 : 500 }),
      g === 'connect' && linked && F('Chấm đã nối', { ...abs(37, 6, 8, 8), radius: '999px', fill: c('good'), boxShadows: ['0px 0px 8px 0px rgba(61, 220, 113, 0.8)'] }))))
  k.island = (g, tone, text, p = {}) => H('Thông báo nổi', { ...abs(55, 46, 280, 52), radius: '26px', padding: '0px 18px 0px 8px', gap: '10px', zIndex: 9, fill: '#0B0D14', border: '1px solid rgba(255, 255, 255, 0.10)', boxShadows: ['0px 18px 40px -14px rgba(0, 0, 0, 0.75)'], ...p }, I(g, { theme: 'dark', shape: 'round', tone, size: 36 }), T(text, 'headline', '#FFFFFF', { fontSize: '14px' }))
  return k
}
