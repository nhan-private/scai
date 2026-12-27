// SCAI · icon kính sáu lớp. Sinh từ tools/design trong kho mã SCAI (glyphs.mjs, tokens.mjs): sửa ở đó rồi chạy build.mjs.
// Lớp, từ dưới lên: 1 bóng nền · 2 vỏ kính · 3 kính mờ · 4 khúc xạ · 5 biểu tượng · 6 điểm sáng. Ánh sáng luôn từ góc trên trái.
import * as React from "react"
import { useId, useState } from "react"
import { motion, useMotionValue, useReducedMotion, useSpring, useTransform } from "framer-motion"
import { addPropertyControls, ControlType } from "framer"

type Part = string | { d: string; fill?: boolean; w?: number }
const GLYPHS: Record<string, [string, Part[]]> = {"monitor":["Màn hình giám sát",["M5.9 4.5h12.2a2.9 2.9 0 0 1 2.9 2.9v6.45a2.9 2.9 0 0 1 -2.9 2.9h-12.2a2.9 2.9 0 0 1 -2.9 -2.9v-6.45a2.9 2.9 0 0 1 2.9 -2.9Z","M12 16.75v3","M8.75 19.75h6.5","M6.5 11h2l1.6-3 2.7 5.4 1.6-2.4h3.1"]],
    "sliders":["Thanh chỉnh",["M3.75 7.75h7.4","M16.85 7.75h3.4","M11.15 7.75a2.85 2.85 0 1 0 5.7 0a2.85 2.85 0 1 0 -5.7 0Z","M3.75 16.25h3.4","M12.85 16.25h7.4","M7.15 16.25a2.85 2.85 0 1 0 5.7 0a2.85 2.85 0 1 0 -5.7 0Z"]],
    "camera":["Máy ảnh",["M3.25 9.35a2.6 2.6 0 0 1 2.6-2.6h1.5c.62 0 1.2-.3 1.55-.82l.6-.86c.35-.51.93-.82 1.55-.82h1.9c.62 0 1.2.31 1.55.82l.6.86c.35.52.93.82 1.55.82h1.5a2.6 2.6 0 0 1 2.6 2.6v7.8a2.6 2.6 0 0 1-2.6 2.6H5.85a2.6 2.6 0 0 1-2.6-2.6Z","M8.45 13a3.55 3.55 0 1 0 7.1 0a3.55 3.55 0 1 0 -7.1 0Z"]],
    "library":["Thư viện ảnh",["M6.05 7h8.15a2.8 2.8 0 0 1 2.8 2.8v7.4a2.8 2.8 0 0 1 -2.8 2.8h-8.15a2.8 2.8 0 0 1 -2.8 -2.8v-7.4a2.8 2.8 0 0 1 2.8 -2.8Z","M8 3.75h9.75a3 3 0 0 1 3 3v9.5","m3.6 17.4 3.2-3.3a1.5 1.5 0 0 1 2.15 0l2.35 2.4 1-1a1.5 1.5 0 0 1 2.1 0l2.3 2.3",{"d":"M11.45 10.9a1.25 1.25 0 1 0 2.5 0a1.25 1.25 0 1 0 -2.5 0Z","fill":true}]],
    "connect":["Kết nối",["M10.15 13.85a3.95 3.95 0 0 0 5.6 0l2.95-2.95a3.96 3.96 0 0 0-5.6-5.6l-.9.9","M13.85 10.15a3.95 3.95 0 0 0-5.6 0L5.3 13.1a3.96 3.96 0 0 0 5.6 5.6l.9-.9"]],
    "settings":["Cài đặt",["M10.424 5.437L10.677 3.148A8.95 8.95 0 0 1 13.323 3.148L13.576 5.437A6.75 6.75 0 0 1 15.527 6.245L17.324 4.805A8.95 8.95 0 0 1 19.195 6.676L17.755 8.473A6.75 6.75 0 0 1 18.563 10.424L20.852 10.677A8.95 8.95 0 0 1 20.852 13.323L18.563 13.576A6.75 6.75 0 0 1 17.755 15.527L19.195 17.324A8.95 8.95 0 0 1 17.324 19.195L15.527 17.755A6.75 6.75 0 0 1 13.576 18.563L13.323 20.852A8.95 8.95 0 0 1 10.677 20.852L10.424 18.563A6.75 6.75 0 0 1 8.473 17.755L6.676 19.195A8.95 8.95 0 0 1 4.805 17.324L6.245 15.527A6.75 6.75 0 0 1 5.437 13.576L3.148 13.323A8.95 8.95 0 0 1 3.148 10.677L5.437 10.424A6.75 6.75 0 0 1 6.245 8.473L4.805 6.676A8.95 8.95 0 0 1 6.676 4.805L8.473 6.245A6.75 6.75 0 0 1 10.424 5.437Z","M9.3 12a2.7 2.7 0 1 0 5.4 0a2.7 2.7 0 1 0 -5.4 0Z"]],
    "aperture":["Khẩu độ",["M3.25 12a8.75 8.75 0 1 0 17.5 0a8.75 8.75 0 1 0 -17.5 0Z",{"d":"M15.619 12.769L8.933 20.195M13.143 15.519L3.37 13.442M9.524 14.75L6.437 5.246M8.381 11.231L15.067 3.805M10.857 8.481L20.63 10.558M14.476 9.25L17.563 18.754","w":1.5}]],
    "speed":["Tốc độ màn trập",["M5.2 18.4a9 9 0 1 1 13.6 0","m12 13 3.9-4.4",{"d":"M10.5 13a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0Z","fill":true}]],
    "iso":["Độ nhạy",["M7.75 3.75h8.5a4 4 0 0 1 4 4v8.5a4 4 0 0 1 -4 4h-8.5a4 4 0 0 1 -4 -4v-8.5a4 4 0 0 1 4 -4Z",{"d":"M7.25 8.25a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z","fill":true},{"d":"M11 8.25a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z","fill":true},{"d":"M14.75 8.25a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z","fill":true},{"d":"M7 12a1.25 1.25 0 1 0 2.5 0a1.25 1.25 0 1 0 -2.5 0Z","fill":true},{"d":"M10.75 12a1.25 1.25 0 1 0 2.5 0a1.25 1.25 0 1 0 -2.5 0Z","fill":true},{"d":"M14.5 12a1.25 1.25 0 1 0 2.5 0a1.25 1.25 0 1 0 -2.5 0Z","fill":true},{"d":"M6.7 15.75a1.55 1.55 0 1 0 3.1 0a1.55 1.55 0 1 0 -3.1 0Z","fill":true},{"d":"M10.45 15.75a1.55 1.55 0 1 0 3.1 0a1.55 1.55 0 1 0 -3.1 0Z","fill":true},{"d":"M14.2 15.75a1.55 1.55 0 1 0 3.1 0a1.55 1.55 0 1 0 -3.1 0Z","fill":true}]],
    "kelvin":["Nhiệt độ màu",["M9.25 13.6V6a2.75 2.75 0 0 1 5.5 0v7.6a4.4 4.4 0 1 1-5.5 0Z","M12 9.5v5",{"d":"M10.1 17a1.9 1.9 0 1 0 3.8 0a1.9 1.9 0 1 0 -3.8 0Z","fill":true}]],
    "ev":["Bù sáng",["M7.75 3.75h8.5a4 4 0 0 1 4 4v8.5a4 4 0 0 1 -4 4h-8.5a4 4 0 0 1 -4 -4v-8.5a4 4 0 0 1 4 -4Z","M6.9 17.1 17.1 6.9","M8.75 6.85v3.8M6.85 8.75h3.8","M13.35 15.25h3.8"]],
    "metering":["Đo sáng",["M6.2 5h11.6a3.2 3.2 0 0 1 3.2 3.2v7.6a3.2 3.2 0 0 1 -3.2 3.2h-11.6a3.2 3.2 0 0 1 -3.2 -3.2v-7.6a3.2 3.2 0 0 1 3.2 -3.2Z","M8.6 12a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0 -6.8 0Z",{"d":"M10.9 12a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0Z","fill":true}]],
    "burst":["Chụp liên tiếp",["M5.95 9.25h6.35a2.7 2.7 0 0 1 2.7 2.7v5.35a2.7 2.7 0 0 1 -2.7 2.7h-6.35a2.7 2.7 0 0 1 -2.7 -2.7v-5.35a2.7 2.7 0 0 1 2.7 -2.7Z","M7 6.5h8.25A2.75 2.75 0 0 1 18 9.25v7","M10.75 3.75H18a2.75 2.75 0 0 1 2.75 2.75v6"]],
    "focus":["Lấy nét",["M3.75 8.5V6.25a2.5 2.5 0 0 1 2.5-2.5h2.25","M15.5 3.75h2.25a2.5 2.5 0 0 1 2.5 2.5v2.25","M20.25 15.5v2.25a2.5 2.5 0 0 1-2.5 2.5h-2.25","M8.5 20.25h-2.25a2.5 2.5 0 0 1-2.5-2.5v-2.25","M9.1 12a2.9 2.9 0 1 0 5.8 0a2.9 2.9 0 1 0 -5.8 0Z"]],
    "peaking":["Focus Peaking",["m3.75 18.75 6.75-9.4a1.85 1.85 0 0 1 3 0l6.75 9.4","M12 3.5v1.9","m6.15 5.85 1.25 1.4","m17.85 5.85-1.25 1.4"]],
    "zebra":["Sọc cảnh báo sáng",["M7.75 3.75h8.5a4 4 0 0 1 4 4v8.5a4 4 0 0 1 -4 4h-8.5a4 4 0 0 1 -4 -4v-8.5a4 4 0 0 1 4 -4Z","M4.3 13.1l8.8-8.8","M5.1 18.9 18.9 5.1","M10.9 19.7l8.8-8.8"]],
    "false-color":["Màu giả",["M7.75 3.75h8.5a4 4 0 0 1 4 4v8.5a4 4 0 0 1 -4 4h-8.5a4 4 0 0 1 -4 -4v-8.5a4 4 0 0 1 4 -4Z","M3.75 9.25h16.5","M3.75 14.75h16.5",{"d":"M3.75 9.25h16.5v5.5H3.75Z","fill":true}]],
    "histogram":["Histogram",["M3.75 19.5h16.5","M4.75 19.5c2.5 0 2.3-9 4.6-9 2 0 1.8 4 3.5 4 1.9 0 1.6-9.75 3.6-9.75 1.9 0 1.5 14.75 2.8 14.75"]],
    "waveform":["Waveform",["M6.2 4.5h11.6a3.2 3.2 0 0 1 3.2 3.2v8.6a3.2 3.2 0 0 1 -3.2 3.2h-11.6a3.2 3.2 0 0 1 -3.2 -3.2v-8.6a3.2 3.2 0 0 1 3.2 -3.2Z","M6.4 15.4c1-4.9 2.2-6.6 3.5-3.8 1.2 2.7 2.3 3 3.4-.7 1-3.3 2.4-3.4 4.3-.9"]],
    "vectorscope":["Vectorscope",["M3.25 12a8.75 8.75 0 1 0 17.5 0a8.75 8.75 0 1 0 -17.5 0Z","M12 3.25v2.5M12 18.25v2.5M3.25 12h2.5M18.25 12h2.5",{"d":"M11.2 13.1c-1.1-1.1.3-2.2 1.5-3.2 1.5-1.2 3.3-2.4 3.9-1.8.6.6-.6 2.4-1.8 3.9-1 1.2-2.5 2.2-3.6 1.1Z","fill":true}]],
    "lut":["LUT",["M10.9 3.55a2.2 2.2 0 0 1 2.2 0l5.5 3.15a2.2 2.2 0 0 1 1.1 1.9v6.8a2.2 2.2 0 0 1-1.1 1.9l-5.5 3.15a2.2 2.2 0 0 1-2.2 0L5.4 17.3a2.2 2.2 0 0 1-1.1-1.9V8.6a2.2 2.2 0 0 1 1.1-1.9Z","M4.7 7.55 12 11.8l7.3-4.25","M12 11.8v8.6"]],
    "compare":["Trước và sau",["M6.2 5h11.6a3.2 3.2 0 0 1 3.2 3.2v7.6a3.2 3.2 0 0 1 -3.2 3.2h-11.6a3.2 3.2 0 0 1 -3.2 -3.2v-7.6a3.2 3.2 0 0 1 3.2 -3.2Z","M12 3v18",{"d":"M12 5h5.8a3.2 3.2 0 0 1 3.2 3.2v7.6a3.2 3.2 0 0 1-3.2 3.2H12Z","fill":true}]],
    "grid":["Lưới",["M7.55 3.75h8.9a3.8 3.8 0 0 1 3.8 3.8v8.9a3.8 3.8 0 0 1 -3.8 3.8h-8.9a3.8 3.8 0 0 1 -3.8 -3.8v-8.9a3.8 3.8 0 0 1 3.8 -3.8Z","M9.25 3.75v16.5M14.75 3.75v16.5M3.75 9.25h16.5M3.75 14.75h16.5"]],
    "aspect":["Khung hình",["M6.2 5h11.6a3.2 3.2 0 0 1 3.2 3.2v7.6a3.2 3.2 0 0 1 -3.2 3.2h-11.6a3.2 3.2 0 0 1 -3.2 -3.2v-7.6a3.2 3.2 0 0 1 3.2 -3.2Z","M6.75 11.5V9h2.75","M17.25 12.5V15H14.5"]],
    "fit":["Vừa khung",["M3.5 7.4V5.9a2.4 2.4 0 0 1 2.4-2.4h1.5","M16.6 3.5h1.5a2.4 2.4 0 0 1 2.4 2.4v1.5","M20.5 16.6v1.5a2.4 2.4 0 0 1-2.4 2.4h-1.5","M7.4 20.5h-1.5a2.4 2.4 0 0 1-2.4-2.4v-1.5","M8.9 8.5h6.2a1.9 1.9 0 0 1 1.9 1.9v3.2a1.9 1.9 0 0 1 -1.9 1.9h-6.2a1.9 1.9 0 0 1 -1.9 -1.9v-3.2a1.9 1.9 0 0 1 1.9 -1.9Z"]],
    "layers":["Lớp phủ",["m12 3.9 8.25 4.3L12 12.5 3.75 8.2Z","m3.75 12.1 8.25 4.3 8.25-4.3","m3.75 16 8.25 4.3 8.25-4.3"]],
    "layers-off":["Tắt lớp phủ",["M8.39 5.78 12 3.9l8.25 4.3-6.21 3.24","M4.96 7.57 3.75 8.2l3.86 2.01","M3.75 14.2 12 18.5l2.57-1.34","m17.98 15.38 2.27-1.18","M4.25 4.25 19.75 19.75"]],
    "source":["Nguồn video",["M10.25 4.5h7a3 3 0 0 1 3 3v9a3 3 0 0 1-3 3h-7","M3.5 12h10.75","m10.5 8.1 3.9 3.9-3.9 3.9"]],
    "fullscreen":["Toàn màn hình",["M3.75 8.75V6.25a2.5 2.5 0 0 1 2.5-2.5h2.5","M15.25 3.75h2.5a2.5 2.5 0 0 1 2.5 2.5v2.5","M20.25 15.25v2.5a2.5 2.5 0 0 1-2.5 2.5h-2.5","M8.75 20.25h-2.5a2.5 2.5 0 0 1-2.5-2.5v-2.5"]],
    "fullscreen-exit":["Thoát toàn màn hình",["M9 3.75v2.75A2.5 2.5 0 0 1 6.5 9H3.75","M15 3.75v2.75A2.5 2.5 0 0 0 17.5 9h2.75","M15 20.25V17.5a2.5 2.5 0 0 1 2.5-2.5h2.75","M9 20.25V17.5A2.5 2.5 0 0 0 6.5 15H3.75"]],
    "audio":["Âm thanh",["M4.5 10v4M8.25 6.75v10.5M12 9.25v5.5M15.75 4.5v15M19.5 10v4"]],
    "rotate":["Xoay",["M20 12a8 8 0 1 1-2.6-5.9","M20.1 3.6v4.3h-4.3"]],
    "video":["Quay phim",["M5.75 6.25h7a3 3 0 0 1 3 3v5.5a3 3 0 0 1 -3 3h-7a3 3 0 0 1 -3 -3v-5.5a3 3 0 0 1 3 -3Z","m15.75 10.7 4.1-2.55a.75.75 0 0 1 1.15.64v6.42a.75.75 0 0 1-1.15.64l-4.1-2.55"]],
    "video-off":["Không có hình",["M9.4 6.25h3.35a3 3 0 0 1 3 3v3.2","M5.6 6.27a3 3 0 0 0-2.85 2.98v5.5a3 3 0 0 0 3 3h7a3 3 0 0 0 2.6-1.5","m15.75 10.7 4.1-2.55a.75.75 0 0 1 1.15.64v6.42","M4.25 4.25 19.75 19.75"]],
    "record":["Quay",["M3.25 12a8.75 8.75 0 1 0 17.5 0a8.75 8.75 0 1 0 -17.5 0Z",{"d":"M7.4 12a4.6 4.6 0 1 0 9.2 0a4.6 4.6 0 1 0 -9.2 0Z","fill":true}]],
    "play":["Phát",["M7.75 5.85v12.3c0 .86.95 1.38 1.67.92l9.6-6.15a1.09 1.09 0 0 0 0-1.84l-9.6-6.15a1.09 1.09 0 0 0-1.67.92Z"]],
    "pause":["Tạm dừng",["M8.5 5.5v13","M15.5 5.5v13"]],
    "play-circle":["Phát video",["M3.25 12a8.75 8.75 0 1 0 17.5 0a8.75 8.75 0 1 0 -17.5 0Z",{"d":"M10.1 9.1v5.8c0 .62.68 1 1.2.66l4.5-2.9a.79.79 0 0 0 0-1.32l-4.5-2.9a.79.79 0 0 0-1.2.66Z","fill":true}]],
    "replay":["Phát lại",["M4 12a8 8 0 1 0 2.6-5.9","M3.9 3.6v4.3h4.3"]],
    "back":["Lùi nhanh",["M18.5 18.1L12.3 12L18.5 5.9","M11.7 18.1L5.5 12L11.7 5.9"]],
    "forward":["Tới nhanh",["M5.5 5.9L11.7 12L5.5 18.1","M12.3 5.9L18.5 12L12.3 18.1"]],
    "timer":["Hẹn giờ",["M4.5 13.25a7.5 7.5 0 1 0 15 0a7.5 7.5 0 1 0 -15 0Z","M12 13.25V9.4","M9.5 2.9h5","M12 2.9v2.85","m18.15 6.35 1.2-1.2"]],
    "usb":["USB",["M12 18.6V4.4","m9.5 6.6 2.5-3 2.5 3","M12 15.9 7.9 13.6a1.6 1.6 0 0 1-.8-1.4V10.8","m12 13.3 4.1-2.3a1.6 1.6 0 0 0 .8-1.4V8.8",{"d":"M10.25 19.6a1.75 1.75 0 1 0 3.5 0a1.75 1.75 0 1 0 -3.5 0Z","fill":true},{"d":"M5.5 9.6a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0Z","fill":true},{"d":"M16.05 6h1.7a0.6 0.6 0 0 1 0.6 0.6v1.7a0.6 0.6 0 0 1 -0.6 0.6h-1.7a0.6 0.6 0 0 1 -0.6 -0.6v-1.7a0.6 0.6 0 0 1 0.6 -0.6Z","fill":true}]],
    "wifi":["Wi-Fi",["M3.25 9.35a12.6 12.6 0 0 1 17.5 0","M6.35 12.85a8.2 8.2 0 0 1 11.3 0","M9.4 16.2a3.9 3.9 0 0 1 5.2 0",{"d":"M10.65 19.2a1.35 1.35 0 1 0 2.7 0a1.35 1.35 0 1 0 -2.7 0Z","fill":true}]],
    "wifi-search":["Tìm Wi-Fi",["M3.25 9.35a12.6 12.6 0 0 1 17.5 0","M6.35 12.85a8.2 8.2 0 0 1 4.4-2.2",{"d":"M7.85 17.2a1.35 1.35 0 1 0 2.7 0a1.35 1.35 0 1 0 -2.7 0Z","fill":true},"M12.65 15.75a3.1 3.1 0 1 0 6.2 0a3.1 3.1 0 1 0 -6.2 0Z","m18.1 18.1 2.4 2.4"]],
    "bluetooth":["Bluetooth",["m6.75 7.6 10.5 8.8L12 20.75V3.25l5.25 4.35-10.5 8.8"]],
    "bluetooth-search":["Tìm Bluetooth",["m3.5 7.6 10 8.8-5 4.35V3.25l5 4.35-10 8.8","M17 9.6a4.4 4.4 0 0 1 0 4.8","M19.6 7.6a8.2 8.2 0 0 1 0 8.8"]],
    "link-off":["Ngắt kết nối",["m16.9 12.7 1.8-1.8a3.96 3.96 0 0 0-5.6-5.6l-1.8 1.8","m7.1 11.3-1.8 1.8a3.96 3.96 0 0 0 5.6 5.6l1.8-1.8","M4.25 4.25 19.75 19.75"]],
    "phone":["Điện thoại",["M9.5 2.75h5a3 3 0 0 1 3 3v12.5a3 3 0 0 1 -3 3h-5a3 3 0 0 1 -3 -3v-12.5a3 3 0 0 1 3 -3Z","M10.75 18.25h2.5"]],
    "card":["Thẻ nhớ",["M9.55 3.25h6.2a2.75 2.75 0 0 1 2.75 2.75v12a2.75 2.75 0 0 1-2.75 2.75h-7.5A2.75 2.75 0 0 1 5.5 18V7.65c0-.6.24-1.18.66-1.6l1.9-1.98a2.1 2.1 0 0 1 1.49-.82Z","M10 7v2.5M12.75 7v2.5M15.5 7v2.5"]],
    "battery":["Pin",["M5.65 7.25h10.2a2.9 2.9 0 0 1 2.9 2.9v3.7a2.9 2.9 0 0 1 -2.9 2.9h-10.2a2.9 2.9 0 0 1 -2.9 -2.9v-3.7a2.9 2.9 0 0 1 2.9 -2.9Z","M21.25 10.75v2.5",{"d":"M6.4 9.6h5.6a1.3 1.3 0 0 1 1.3 1.3v2.2a1.3 1.3 0 0 1 -1.3 1.3h-5.6a1.3 1.3 0 0 1 -1.3 -1.3v-2.2a1.3 1.3 0 0 1 1.3 -1.3Z","fill":true}]],
    "sync":["Đồng bộ",["M19.9 11.1A8 8 0 0 0 5.6 7.2L4 9","M4 4.6V9h4.4","M4.1 12.9a8 8 0 0 0 14.3 3.9L20 15","M20 19.4V15h-4.4"]],
    "transfer":["Truyền tệp",["M4 8.25h15.5","m15.75 4.5 3.75 3.75L15.75 12","M20 15.75H4.5","M8.25 12 4.5 15.75l3.75 3.75"]],
    "download":["Tải về",["M12 4v11","m7.75 10.9 4.25 4.35 4.25-4.35","M4.5 15.75v1.75a2.75 2.75 0 0 0 2.75 2.75h9.5a2.75 2.75 0 0 0 2.75-2.75v-1.75"]],
    "share":["Chia sẻ",["M14.65 5.75a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0Z","M3.9 12a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0Z","M14.65 18.25a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0Z","m8.8 10.7 6.2-3.6","m8.8 13.3 6.2 3.6"]],
    "folder":["Thư mục",["M3.25 7.25a2.75 2.75 0 0 1 2.75-2.75h2.9c.75 0 1.46.3 1.98.84l.9.92c.4.4.95.64 1.52.64H18a2.75 2.75 0 0 1 2.75 2.75V16.5A2.75 2.75 0 0 1 18 19.25H6a2.75 2.75 0 0 1-2.75-2.75Z"]],
    "folder-add":["Thêm thư mục",["M3.25 7.25a2.75 2.75 0 0 1 2.75-2.75h2.9c.75 0 1.46.3 1.98.84l.9.92c.4.4.95.64 1.52.64H18a2.75 2.75 0 0 1 2.75 2.75V16.5A2.75 2.75 0 0 1 18 19.25H6a2.75 2.75 0 0 1-2.75-2.75Z","M12 10.4v5.2M9.4 13h5.2"]],
    "trash":["Xóa",["M4.5 6.75h15","M9 6.5l.35-1.6A1.75 1.75 0 0 1 11.05 3.5h1.9c.82 0 1.53.58 1.7 1.4L15 6.5","M6.25 6.9l.7 11.1a2.6 2.6 0 0 0 2.6 2.45h4.9a2.6 2.6 0 0 0 2.6-2.45l.7-11.1","M10.25 10.75v5.5M13.75 10.75v5.5"]],
    "edit":["Sửa",["M14.9 5.1a2.35 2.35 0 0 1 3.32 0l.68.68a2.35 2.35 0 0 1 0 3.32L9 19l-5 1 1-5Z","m13.1 6.9 4 4"]],
    "copy":["Sao chép",["M11.05 8.25h6.4a2.8 2.8 0 0 1 2.8 2.8v6.4a2.8 2.8 0 0 1 -2.8 2.8h-6.4a2.8 2.8 0 0 1 -2.8 -2.8v-6.4a2.8 2.8 0 0 1 2.8 -2.8Z","M15.5 5.1a2.75 2.75 0 0 0-2.35-1.35H6.5A2.75 2.75 0 0 0 3.75 6.5v6.65c0 1 .54 1.88 1.35 2.35"]],
    "image":["Ảnh",["M6.45 4.25h11.1a3.2 3.2 0 0 1 3.2 3.2v9.1a3.2 3.2 0 0 1 -3.2 3.2h-11.1a3.2 3.2 0 0 1 -3.2 -3.2v-9.1a3.2 3.2 0 0 1 3.2 -3.2Z","m3.7 16.6 3.7-3.8a1.7 1.7 0 0 1 2.45 0l3 3.1 1.5-1.5a1.7 1.7 0 0 1 2.4 0l3.6 3.6",{"d":"M13.9 9a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0Z","fill":true}]],
    "frame":["Khung ảnh",["M6.35 3.25h11.3a2.6 2.6 0 0 1 2.6 2.6v12.3a2.6 2.6 0 0 1 -2.6 2.6h-11.3a2.6 2.6 0 0 1 -2.6 -2.6v-12.3a2.6 2.6 0 0 1 2.6 -2.6Z","M8 6.4h8a1.1 1.1 0 0 1 1.1 1.1v5.4a1.1 1.1 0 0 1 -1.1 1.1h-8a1.1 1.1 0 0 1 -1.1 -1.1v-5.4a1.1 1.1 0 0 1 1.1 -1.1Z","M7.2 17.4h4.1M15.2 17.4h1.6"]],
    "image-add":["Thêm ảnh",["M12.5 4.25H6.45a3.2 3.2 0 0 0-3.2 3.2v9.1a3.2 3.2 0 0 0 3.2 3.2h11.1a3.2 3.2 0 0 0 3.2-3.2V12","m3.7 16.6 3.7-3.8a1.7 1.7 0 0 1 2.45 0l3 3.1 1.5-1.5a1.7 1.7 0 0 1 2.4 0l3.6 3.6","M18.25 3v5.5M15.5 5.75H21"]],
    "raw":["RAW",["M7.85 4.25h8.3a3.6 3.6 0 0 1 3.6 3.6v8.3a3.6 3.6 0 0 1 -3.6 3.6h-8.3a3.6 3.6 0 0 1 -3.6 -3.6v-8.3a3.6 3.6 0 0 1 3.6 -3.6Z","M12 4.25v15.5M4.25 12h15.5",{"d":"M4.25 7.85a3.6 3.6 0 0 1 3.6-3.6H12V12H4.25Z","fill":true},{"d":"M12 12h7.75v4.15a3.6 3.6 0 0 1-3.6 3.6H12Z","fill":true}]],
    "storage":["Bộ nhớ",["M4.25 6.75c0-1.8 3.47-3.25 7.75-3.25s7.75 1.45 7.75 3.25S16.28 10 12 10 4.25 8.55 4.25 6.75Z","M4.25 6.75v10.5c0 1.8 3.47 3.25 7.75 3.25s7.75-1.45 7.75-3.25V6.75","M4.25 12c0 1.8 3.47 3.25 7.75 3.25S19.75 13.8 19.75 12"]],
    "clean":["Dọn dẹp",["M13.1 4.6a2.4 2.4 0 0 1 3.4 0l3.4 3.4a2.4 2.4 0 0 1 0 3.4l-7.35 7.35a2.4 2.4 0 0 1-1.7.7h-1.7a2.4 2.4 0 0 1-1.7-.7L4.6 15.9a2.4 2.4 0 0 1 0-3.4Z","m8.7 9 6.8 6.8","M11 19.45h8.75"]],
    "calendar":["Ngày",["M6.95 5h10.1a3.2 3.2 0 0 1 3.2 3.2v8.85a3.2 3.2 0 0 1 -3.2 3.2h-10.1a3.2 3.2 0 0 1 -3.2 -3.2v-8.85a3.2 3.2 0 0 1 3.2 -3.2Z","M3.75 10h16.5","M8.25 3.25v3.4M15.75 3.25v3.4",{"d":"M7.15 14.6a1.25 1.25 0 1 0 2.5 0a1.25 1.25 0 1 0 -2.5 0Z","fill":true},{"d":"M11.15 14.6a1.25 1.25 0 1 0 2.5 0a1.25 1.25 0 1 0 -2.5 0Z","fill":true}]],
    "filter":["Bộ lọc",["M4 7.25h16","M7 12h10","M10 16.75h4"]],
    "sort":["Sắp xếp",["M4 7.25h9.5","M4 12h6.75","M4 16.75h4","M17 5.75v12.5","m13.75 15 3.25 3.35L20.25 15"]],
    "list":["Danh sách",["M9.25 6.75h11","M9.25 12h11","M9.25 17.25h11",{"d":"M3.65 6.75a1.35 1.35 0 1 0 2.7 0a1.35 1.35 0 1 0 -2.7 0Z","fill":true},{"d":"M3.65 12a1.35 1.35 0 1 0 2.7 0a1.35 1.35 0 1 0 -2.7 0Z","fill":true},{"d":"M3.65 17.25a1.35 1.35 0 1 0 2.7 0a1.35 1.35 0 1 0 -2.7 0Z","fill":true}]],
    "tiles":["Ô lưới",["M5.95 3.75h2.6a2.2 2.2 0 0 1 2.2 2.2v2.6a2.2 2.2 0 0 1 -2.2 2.2h-2.6a2.2 2.2 0 0 1 -2.2 -2.2v-2.6a2.2 2.2 0 0 1 2.2 -2.2Z","M15.45 3.75h2.6a2.2 2.2 0 0 1 2.2 2.2v2.6a2.2 2.2 0 0 1 -2.2 2.2h-2.6a2.2 2.2 0 0 1 -2.2 -2.2v-2.6a2.2 2.2 0 0 1 2.2 -2.2Z","M5.95 13.25h2.6a2.2 2.2 0 0 1 2.2 2.2v2.6a2.2 2.2 0 0 1 -2.2 2.2h-2.6a2.2 2.2 0 0 1 -2.2 -2.2v-2.6a2.2 2.2 0 0 1 2.2 -2.2Z","M15.45 13.25h2.6a2.2 2.2 0 0 1 2.2 2.2v2.6a2.2 2.2 0 0 1 -2.2 2.2h-2.6a2.2 2.2 0 0 1 -2.2 -2.2v-2.6a2.2 2.2 0 0 1 2.2 -2.2Z"]],
    "select-all":["Chọn hết",["M10.45 3.5h6.85a3.2 3.2 0 0 1 3.2 3.2v6.85a3.2 3.2 0 0 1 -3.2 3.2h-6.85a3.2 3.2 0 0 1 -3.2 -3.2v-6.85a3.2 3.2 0 0 1 3.2 -3.2Z","M3.5 8.5v8.75a3.25 3.25 0 0 0 3.25 3.25h8.75","m10.75 10.2 2.3 2.3 4-4.3"]],
    "check":["Xong",["m4.75 12.6 4.6 4.65L19.25 7"]],
    "check-circle":["Đã xong",["M3.25 12a8.75 8.75 0 1 0 17.5 0a8.75 8.75 0 1 0 -17.5 0Z","m8.1 12.3 2.7 2.7 5.2-5.5"]],
    "ring":["Chưa chọn",["M4 12a8 8 0 1 0 16 0a8 8 0 1 0 -16 0Z"]],
    "none":["Không dùng",["M3.75 12a8.25 8.25 0 1 0 16.5 0a8.25 8.25 0 1 0 -16.5 0Z","M6.25 17.75L17.75 6.25"]],
    "close":["Đóng",["m6.4 6.4 11.2 11.2M17.6 6.4 6.4 17.6"]],
    "plus":["Thêm",["M12 5v14M5 12h14"]],
    "minus":["Bớt",["M5 12h14"]],
    "chevron-right":["Mở",["M8.9 5.9L15.1 12L8.9 18.1"]],
    "chevron-left":["Quay lại",["M15.1 18.1L8.9 12L15.1 5.9"]],
    "chevron-up":["Lên",["M5.9 15.1L12 8.9L18.1 15.1"]],
    "chevron-down":["Xuống",["M18.1 8.9L12 15.1L5.9 8.9"]],
    "search":["Tìm",["M10.75 4.5a6.25 6.25 0 1 0 0 12.5a6.25 6.25 0 1 0 0-12.5Z","m15.35 15.35 4.4 4.4"]],
    "zoom-in":["Phóng to",["M10.75 4.5a6.25 6.25 0 1 0 0 12.5a6.25 6.25 0 1 0 0-12.5Z","m15.35 15.35 4.4 4.4","M10.75 8.1v5.3M8.1 10.75h5.3"]],
    "zoom-out":["Thu nhỏ",["M10.75 4.5a6.25 6.25 0 1 0 0 12.5a6.25 6.25 0 1 0 0-12.5Z","m15.35 15.35 4.4 4.4","M8.1 10.75h5.3"]],
    "star":["Sao",["M12 3.9L14.439 9.243L20.274 9.912L15.947 13.882L17.114 19.638L12 16.75L6.886 19.638L8.053 13.882L3.726 9.912L9.561 9.243Z"]],
    "star-fill":["Đã chấm sao",["M12 3.9L14.439 9.243L20.274 9.912L15.947 13.882L17.114 19.638L12 16.75L6.886 19.638L8.053 13.882L3.726 9.912L9.561 9.243Z",{"d":"M12 3.9L14.439 9.243L20.274 9.912L15.947 13.882L17.114 19.638L12 16.75L6.886 19.638L8.053 13.882L3.726 9.912L9.561 9.243Z","fill":true}]],
    "heart":["Yêu thích",["M12 20.2S3.75 15.6 3.75 9.75A4.5 4.5 0 0 1 12 7.3a4.5 4.5 0 0 1 8.25 2.45c0 5.85-8.25 10.45-8.25 10.45Z"]],
    "heart-fill":["Đã yêu thích",["M12 20.2S3.75 15.6 3.75 9.75A4.5 4.5 0 0 1 12 7.3a4.5 4.5 0 0 1 8.25 2.45c0 5.85-8.25 10.45-8.25 10.45Z",{"d":"M12 20.2S3.75 15.6 3.75 9.75A4.5 4.5 0 0 1 12 7.3a4.5 4.5 0 0 1 8.25 2.45c0 5.85-8.25 10.45-8.25 10.45Z","fill":true}]],
    "lock":["Khóa",["M7.75 10.25h8.5a3 3 0 0 1 3 3v4.25a3 3 0 0 1 -3 3h-8.5a3 3 0 0 1 -3 -3v-4.25a3 3 0 0 1 3 -3Z","M8 10.25V7.75a4 4 0 0 1 8 0v2.5","M12 14.25v2.4"]],
    "unlock":["Mở khóa",["M7.75 10.25h8.5a3 3 0 0 1 3 3v4.25a3 3 0 0 1 -3 3h-8.5a3 3 0 0 1 -3 -3v-4.25a3 3 0 0 1 3 -3Z","M8 10.25V7.75a4 4 0 0 1 7.6-1.75","M12 14.25v2.4"]],
    "warning":["Cảnh báo",["M10.3 4.55a1.96 1.96 0 0 1 3.4 0l6.95 12.1a1.96 1.96 0 0 1-1.7 2.94H5.05a1.96 1.96 0 0 1-1.7-2.94Z","M12 9.25v4.1",{"d":"M10.9 16.4a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0Z","fill":true}]],
    "alert":["Có lỗi",["M3.25 12a8.75 8.75 0 1 0 17.5 0a8.75 8.75 0 1 0 -17.5 0Z","M12 7.6v5",{"d":"M10.9 16.1a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0Z","fill":true}]],
    "info":["Thông tin",["M3.25 12a8.75 8.75 0 1 0 17.5 0a8.75 8.75 0 1 0 -17.5 0Z","M12 11.4v5",{"d":"M10.9 7.9a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0Z","fill":true}]],
    "refresh":["Làm mới",["M19.75 12a7.75 7.75 0 1 1-2.27-5.48L20 9","M20 4.5V9h-4.5"]],
    "restore":["Khôi phục",["M4.25 12a7.75 7.75 0 1 0 2.27-5.48L4 9","M4 4.5V9h4.5","M12 8v4.35l3 1.8"]],
    "power":["Bật tắt",["M12 3.5v8","M7.1 6.4a7.75 7.75 0 1 0 9.8 0"]],
    "person":["Tên và ảnh đại diện",["M8.15 8.1a3.85 3.85 0 1 0 7.7 0a3.85 3.85 0 1 0 -7.7 0Z","M4.75 20.25c.5-3.6 3.5-5.9 7.25-5.9s6.75 2.3 7.25 5.9"]],
    "shield":["Quyền riêng tư",["M12 20.9s7.25-3 7.25-9.9V6.4a1.2 1.2 0 0 0-.8-1.13l-6.05-2.12a1.2 1.2 0 0 0-.8 0L5.55 5.27a1.2 1.2 0 0 0-.8 1.13V11c0 6.9 7.25 9.9 7.25 9.9Z","m8.75 11.7 2.35 2.35 4.2-4.45"]],
    "bug":["Chẩn đoán",["M8 10.5a4 4 0 0 1 8 0v4.75a4 4 0 0 1-8 0Z","M9.1 7.6a2.9 2.9 0 0 1 5.8 0","M12 11v8M4 13h4M16 13h4M5 7.75l3.2 2M19 7.75l-3.2 2M5 19l3.3-2.2M19 19l-3.3-2.2"]],
    "vibration":["Phản hồi rung",["M10.1 4h3.8a2.6 2.6 0 0 1 2.6 2.6v10.8a2.6 2.6 0 0 1 -2.6 2.6h-3.8a2.6 2.6 0 0 1 -2.6 -2.6v-10.8a2.6 2.6 0 0 1 2.6 -2.6Z","M4 9v6M20 9v6"]],
    "accessibility":["Trợ năng",["M3.25 12a8.75 8.75 0 1 0 17.5 0a8.75 8.75 0 1 0 -17.5 0Z",{"d":"M10.7 7.7a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0Z","fill":true},"M7.75 10.4c2.8.85 5.7.85 8.5 0","M12 11v2.6m0 0-1.9 3.6m1.9-3.6 1.9 3.6"]],
    "globe":["Ngôn ngữ",["M3.25 12a8.75 8.75 0 1 0 17.5 0a8.75 8.75 0 1 0 -17.5 0Z","M3.25 12h17.5","M12 3.25c2.4 2.4 3.6 5.3 3.6 8.75s-1.2 6.35-3.6 8.75c-2.4-2.4-3.6-5.3-3.6-8.75s1.2-6.35 3.6-8.75Z"]],
    "sun":["Sáng",["M8.1 12a3.9 3.9 0 1 0 7.8 0a3.9 3.9 0 1 0 -7.8 0Z","M12 2.9v1.7M12 19.4v1.7M2.9 12h1.7M19.4 12h1.7M5.57 5.57l1.2 1.2M17.23 17.23l1.2 1.2M5.57 18.43l1.2-1.2M17.23 6.77l1.2-1.2"]],
    "moon":["Tối",["M20.2 14.6A8.7 8.7 0 0 1 9.4 3.8a8.7 8.7 0 1 0 10.8 10.8Z"]],
    "theme":["Giao diện",["M3.25 12a8.75 8.75 0 1 0 17.5 0a8.75 8.75 0 1 0 -17.5 0Z",{"d":"M12 3.25a8.75 8.75 0 0 1 0 17.5Z","fill":true}]],
    "glass":["Độ trong của kính",["M6.9 7.5h6.2a3.4 3.4 0 0 1 3.4 3.4v6.2a3.4 3.4 0 0 1 -3.4 3.4h-6.2a3.4 3.4 0 0 1 -3.4 -3.4v-6.2a3.4 3.4 0 0 1 3.4 -3.4Z","M8.25 4.9A3.4 3.4 0 0 1 11 3.5h6.1a3.4 3.4 0 0 1 3.4 3.4V13a3.4 3.4 0 0 1-1.4 2.75","m7 14.6 3.6-3.6"]],
    "sparkles":["Tự động",["M10.25 6C11.917 11.583 11.917 11.583 17.5 13.25C11.917 14.917 11.917 14.917 10.25 20.5C8.583 14.917 8.583 14.917 3 13.25C8.583 11.583 8.583 11.583 10.25 6Z","M18.4 2.7C19.067 4.933 19.067 4.933 21.3 5.6C19.067 6.267 19.067 6.267 18.4 8.5C17.733 6.267 17.733 6.267 15.5 5.6C17.733 4.933 17.733 4.933 18.4 2.7Z"]],
    "book":["Hướng dẫn",["M12 6.75c-2.3-1.7-5-2.2-8.25-1.75v12.75c3.25-.45 5.95.05 8.25 1.75 2.3-1.7 5-2.2 8.25-1.75V5c-3.25-.45-5.95.05-8.25 1.75Z","M12 6.75V19.5"]],
    "temperature":["Nhiệt độ máy",["M8.25 13.6V6a2.75 2.75 0 0 1 5.5 0v7.6a4.4 4.4 0 1 1-5.5 0Z","M11 10.5v4",{"d":"M9.1 17a1.9 1.9 0 1 0 3.8 0a1.9 1.9 0 1 0 -3.8 0Z","fill":true},"M17 5.5h2.5M17 9h2.5"]],
    "logo":["SCAI",[{"d":"M4.6 8.9V7.35A2.75 2.75 0 0 1 7.35 4.6H8.9M15.1 4.6h1.55a2.75 2.75 0 0 1 2.75 2.75V8.9M19.4 15.1v1.55a2.75 2.75 0 0 1-2.75 2.75H15.1M8.9 19.4H7.35a2.75 2.75 0 0 1-2.75-2.75V15.1","w":1.5},{"d":"M7.4 12a4.6 4.6 0 1 0 9.2 0a4.6 4.6 0 1 0 -9.2 0Z","w":1.7},{"d":"M9.75 11.9a2.3 2.3 0 0 1 2.2-2.15","w":1.3}]]}
const TONES: Record<string, any> = {"blue":{"light":{"hi":"rgb(77, 168, 255)","lo":"rgb(0, 86, 210)","tint":"rgba(0, 122, 255, 0.13)","glow":"rgba(0, 122, 255, 0.42)"},"dark":{"hi":"rgb(176, 216, 255)","lo":"rgb(46, 147, 255)","tint":"rgba(10, 132, 255, 0.15)","glow":"rgba(10, 132, 255, 0.46)"}},"teal":{"light":{"hi":"rgb(48, 195, 212)","lo":"rgb(4, 117, 138)","tint":"rgba(0, 170, 190, 0.14)","glow":"rgba(0, 170, 190, 0.42)"},"dark":{"hi":"rgb(172, 241, 249)","lo":"rgb(60, 196, 214)","tint":"rgba(79, 211, 227, 0.12)","glow":"rgba(79, 211, 227, 0.38)"}},"green":{"light":{"hi":"rgb(59, 203, 117)","lo":"rgb(12, 117, 56)","tint":"rgba(31, 168, 85, 0.14)","glow":"rgba(31, 168, 85, 0.42)"},"dark":{"hi":"rgb(162, 242, 185)","lo":"rgb(45, 198, 83)","tint":"rgba(48, 209, 88, 0.12)","glow":"rgba(48, 209, 88, 0.38)"}},"orange":{"light":{"hi":"rgb(255, 177, 74)","lo":"rgb(188, 90, 0)","tint":"rgba(255, 149, 0, 0.15)","glow":"rgba(255, 149, 0, 0.45)"},"dark":{"hi":"rgb(255, 221, 168)","lo":"rgb(255, 159, 10)","tint":"rgba(255, 159, 10, 0.12)","glow":"rgba(255, 159, 10, 0.38)"}},"red":{"light":{"hi":"rgb(255, 122, 112)","lo":"rgb(190, 36, 27)","tint":"rgba(255, 59, 48, 0.12)","glow":"rgba(255, 59, 48, 0.4)"},"dark":{"hi":"rgb(255, 189, 184)","lo":"rgb(255, 90, 80)","tint":"rgba(255, 69, 58, 0.12)","glow":"rgba(255, 69, 58, 0.4)"}},"violet":{"light":{"hi":"rgb(175, 138, 255)","lo":"rgb(88, 43, 192)","tint":"rgba(122, 75, 214, 0.13)","glow":"rgba(122, 75, 214, 0.4)"},"dark":{"hi":"rgb(226, 208, 255)","lo":"rgb(178, 136, 255)","tint":"rgba(191, 90, 242, 0.13)","glow":"rgba(191, 90, 242, 0.38)"}},"neutral":{"light":{"hi":"rgb(120, 130, 154)","lo":"rgb(40, 48, 64)","tint":"rgba(11, 18, 32, 0.06)","glow":"rgba(60, 80, 120, 0.28)"},"dark":{"hi":"rgb(242, 245, 255)","lo":"rgb(154, 163, 184)","tint":"rgba(255, 255, 255, 0.07)","glow":"rgba(160, 180, 220, 0.28)"}}}
const GLASS: Record<"light" | "dark", any> = {"light":{"bodyHi":"rgba(255, 255, 255, 0.88)","bodyLo":"rgba(255, 255, 255, 0.42)","rim":"rgba(255, 255, 255, 0.98)","rimLow":"rgba(255, 255, 255, 0.42)","edge":"rgba(20, 40, 90, 0.12)","warm":"rgba(255, 150, 190, 0.3)","cool":"rgba(80, 190, 255, 0.36)","shadow1":"rgba(20, 44, 100, 0.1)","shadow2":"rgba(20, 44, 100, 0.13)","shadow3":"rgba(20, 44, 100, 0.18)","spec":"rgba(255, 255, 255, 0.8)","caustic":0.46,"depth":"rgba(11, 18, 32, 0.2)"},"dark":{"bodyHi":"rgba(255, 255, 255, 0.18)","bodyLo":"rgba(255, 255, 255, 0.045)","rim":"rgba(255, 255, 255, 0.46)","rimLow":"rgba(255, 255, 255, 0.1)","edge":"rgba(255, 255, 255, 0.09)","warm":"rgba(255, 150, 200, 0.2)","cool":"rgba(110, 200, 255, 0.3)","shadow1":"rgba(0, 0, 0, 0.32)","shadow2":"rgba(0, 0, 0, 0.34)","shadow3":"rgba(0, 0, 0, 0.46)","spec":"rgba(255, 255, 255, 0.4)","caustic":0.44,"depth":"rgba(0, 0, 0, 0.52)"}}
const INK = {"light":"rgb(11, 18, 32)","dark":"rgb(242, 245, 255)"}
const FOCUS = {"light":{"line":"rgb(0, 87, 206)","gap":"rgb(244, 246, 255)"},"dark":{"line":"rgb(140, 200, 255)","gap":"rgb(9, 15, 34)"}}
const S = {"corner":0.3,"symbol":0.56,"logo":0.74,"stroke":1.75,"plainBelow":34}

type Layer = "shadow" | "shell" | "frost" | "refraction" | "symbol" | "specular"
const ORDER: Layer[] = ["shadow", "shell", "frost", "refraction", "symbol", "specular"]
const RELEASE = { type: "spring" as const, stiffness: 525, damping: 27.5, mass: 1 }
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
        : `radial-gradient(90% 70% at 72% 105%, ${st.active ? tt.glow : tt.tint}, transparent 70%), linear-gradient(162deg, ${g.bodyHi} 0%, ${g.bodyLo} 62%), linear-gradient(${tt.tint}, ${tt.tint})${onPicture ? ", linear-gradient(rgba(10, 14, 26, 0.84), rgba(10, 14, 26, 0.84))" : ""}`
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
    const scale = st.down ? (line ? 0.88 : 0.92) : st.hover ? 1.045 : 1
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
