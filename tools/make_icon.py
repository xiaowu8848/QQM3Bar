# -*- coding: utf-8 -*-
"""生成模块图标：M3 底栏 + 单个放大的激活指示器。纯 stdlib，自己写 PNG 编码。

改动原因（用户反馈）：上一版画了 4 个点状图标，远看像四个眼睛，观感瘆人。
这一版只保留一个按钮，并把它放大：整块图标就是一条 M3 导航栏，
栏里只有一个居中的大药丸（active indicator）+ 里面的消息气泡图标。
"""
import struct, zlib, sys, os, math

# M3 baseline 色（material 1.14.0 实测值）
BG_LIGHT   = (0xE8, 0xDE, 0xF8)   # primary90 / secondaryContainer 亮
BG_DARK    = (0x67, 0x50, 0xA4)   # primary40
SURFACE    = (0xFE, 0xF7, 0xFF)   # surfaceContainer（亮主题）
PRIMARY    = (0x67, 0x50, 0xA4)   # primary
ON_PRIMARY = (0xFF, 0xFF, 0xFF)

# 几何比例（相对边长 s）
INSET       = 0.020
CORNER      = 0.235
BAR_W       = 0.820
BAR_H       = 0.360
BAR_CY      = 0.660
BAR_R       = 0.105
PILL_W      = 0.620   # 相对栏宽
PILL_H      = 0.700   # 相对栏高
BUBBLE_W    = 0.560   # 相对药丸宽
BUBBLE_H    = 0.420   # 相对药丸高

_SUB = ((0.25, 0.25), (0.75, 0.25), (0.25, 0.75), (0.75, 0.75))


def _lerp(a, b, t):
    t = 0.0 if t < 0 else (1.0 if t > 1 else t)
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def _rrect_dist(x, y, cx, cy, hw, hh, r):
    """到圆角矩形的有符号距离，内部为负。"""
    dx = abs(x - cx) - (hw - r)
    dy = abs(y - cy) - (hh - r)
    outside = math.hypot(max(dx, 0.0), max(dy, 0.0))
    inside = min(max(dx, dy), 0.0)
    return outside + inside - r


def _cov_rrect(px, py, cx, cy, hw, hh, r):
    hit = 0
    for dx, dy in _SUB:
        if _rrect_dist(px + dx, py + dy, cx, cy, hw, hh, r) < 0:
            hit += 1
    return hit / 4.0


def _cov_circle(px, py, cx, cy, r):
    hit = 0
    for dx, dy in _SUB:
        if math.hypot(px + dx - cx, py + dy - cy) <= r:
            hit += 1
    return hit / 4.0


def _blend(buf, idx, color, alpha):
    if alpha <= 0.0:
        return
    if alpha > 1.0:
        alpha = 1.0
    o = idx * 4
    dr, dg, db, da = buf[o], buf[o + 1], buf[o + 2], buf[o + 3]
    sa = alpha
    sr, sg, sb = color
    da_f = da / 255.0
    out_a = sa + da_f * (1.0 - sa)
    if out_a <= 0.0:
        buf[o] = buf[o + 1] = buf[o + 2] = buf[o + 3] = 0
        return
    buf[o]     = int(round((sr * sa + dr * da_f * (1.0 - sa)) / out_a))
    buf[o + 1] = int(round((sg * sa + dg * da_f * (1.0 - sa)) / out_a))
    buf[o + 2] = int(round((sb * sa + db * da_f * (1.0 - sa)) / out_a))
    buf[o + 3] = int(round(out_a * 255))


def render(size):
    s = float(size)
    px = bytearray(size * size * 4)

    # 1) 圆角方形底：primary 渐层，斜向
    hw = hh = s * (0.5 - INSET)
    r_corner = s * CORNER
    cx = cy = s * 0.5
    for y in range(size):
        for x in range(size):
            cov = _cov_rrect(x, y, cx, cy, hw, hh, r_corner)
            if cov <= 0.0:
                continue
            t = (x / s) * 0.45 + (y / s) * 0.55
            _blend(px, y * size + x, _lerp(BG_LIGHT, BG_DARK, t), cov)

    # 2) 导航栏容器（surfaceContainer）
    bar_hw = s * BAR_W * 0.5
    bar_hh = s * BAR_H * 0.5
    bar_cx = s * 0.5
    bar_cy = s * BAR_CY
    bar_r = s * BAR_R
    for y in range(size):
        for x in range(size):
            cov = _cov_rrect(x, y, bar_cx, bar_cy, bar_hw, bar_hh, bar_r)
            if cov > 0.0:
                _blend(px, y * size + x, SURFACE, cov)

    # 3) 唯一的大激活指示器（primary 药丸）
    pill_hw = s * BAR_W * PILL_W * 0.5
    pill_hh = s * BAR_H * PILL_H * 0.5
    pill_r = min(pill_hw, pill_hh)
    for y in range(size):
        for x in range(size):
            cov = _cov_rrect(x, y, bar_cx, bar_cy, pill_hw, pill_hh, pill_r)
            if cov > 0.0:
                _blend(px, y * size + x, PRIMARY, cov)

    # 4) 药丸里的消息气泡（白），带一个右下小尾巴
    bub_w = pill_hw * 2.0 * BUBBLE_W
    bub_h = pill_hh * 2.0 * BUBBLE_H
    bub_cx = bar_cx
    bub_cy = bar_cy - bub_h * 0.10
    bub_hw = bub_w * 0.5
    bub_hh = bub_h * 0.5
    bub_r = bub_h * 0.42
    tail = bub_h * 0.55
    for y in range(size):
        for x in range(size):
            cov = _cov_rrect(x, y, bub_cx, bub_cy, bub_hw, bub_hh, bub_r)
            if cov <= 0.0:
                tx = bub_cx + bub_hw * 0.30
                ty = bub_cy + bub_hh
                # 尾巴：从气泡底部向右下的一块小三角，用「半平面」近似
                if x >= tx - tail * 0.15 and y >= ty - 1:
                    # 直角三角形斜边：x 越小越高
                    edge = ty + (tx - x) * 0.0
                    cov_t = _cov_circle(x, y, tx + tail * 0.10, ty + tail * 0.25, tail * 0.42)
                    if cov_t > 0.0:
                        _blend(px, y * size + x, ON_PRIMARY, cov_t * 0.0 + cov_t)
            if cov > 0.0:
                _blend(px, y * size + x, ON_PRIMARY, cov)
    return px


def png_write(path, w, h, rgba):
    raw = bytearray()
    for y in range(h):
        raw.append(0)
        raw.extend(rgba[y * w * 4:(y + 1) * w * 4])

    def chunk(typ, data):
        return (struct.pack('>I', len(data)) + typ + data
                + struct.pack('>I', zlib.crc32(typ + data) & 0xffffffff))

    ihdr = struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0)
    data = (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', ihdr)
            + chunk(b'IDAT', zlib.compress(bytes(raw), 9)) + chunk(b'IEND', b''))
    with open(path, 'wb') as f:
        f.write(data)


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else 'res'
    sizes = {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}
    for bucket, size in sizes.items():
        d = os.path.join(out, 'mipmap-' + bucket)
        os.makedirs(d, exist_ok=True)
        px = render(size)
        path = os.path.join(d, 'ic_launcher.png')
        png_write(path, size, size, px)
        print('wrote', path, size)


if __name__ == '__main__':
    main()
