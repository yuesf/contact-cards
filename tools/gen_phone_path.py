"""从原版截图里把听筒图标的轮廓拟合成 Android vector pathData。

思路：
1. 二值化后找**最大连通域**（听筒本身，排除右上角的卡序号和下方的 HD 字）
2. 最近邻放大 + 高斯模糊 + 取 0.5 等值线（marching squares）→ 亚像素平滑轮廓
3. 等弧长重采样 → Catmull-Rom 转三次贝塞尔
4. 归一化到 viewport，输出 pathData

不引入 skimage/cv2，marching squares 自己实现。
用法：python tools/gen_phone_path.py
"""
import numpy as np
from PIL import Image, ImageFilter
from collections import deque

SRC = "screenshots/参考-原版双卡拨号键.png"
CROP = (270, 2090, 326, 2140)   # 够大即可，连通域会挑出听筒
THRESH = 195
UP = 8            # 上采样倍数
BLUR = 5.0        # 高斯模糊半径（上采样后的尺度）
N_POINTS = 40     # 重采样点数


def largest_component(mask):
    h, w = mask.shape
    seen = np.zeros_like(mask, dtype=bool)
    best, best_size = [], 0
    for sy in range(h):
        for sx in range(w):
            if not mask[sy, sx] or seen[sy, sx]:
                continue
            q = deque([(sy, sx)])
            seen[sy, sx] = True
            comp = []
            while q:
                y, x = q.popleft()
                comp.append((y, x))
                for dy in (-1, 0, 1):
                    for dx in (-1, 0, 1):
                        ny, nx = y + dy, x + dx
                        if 0 <= ny < h and 0 <= nx < w and mask[ny, nx] and not seen[ny, nx]:
                            seen[ny, nx] = True
                            q.append((ny, nx))
            if len(comp) > best_size:
                best, best_size = comp, len(comp)
    out = np.zeros_like(mask)
    for y, x in best:
        out[y, x] = True
    return out


def marching_squares(grid, level=0.5):
    """返回闭合等值线的点列（像素坐标，y 向下）。多个回路时取最长的一条。"""
    h, w = grid.shape
    edges = {}          # (点键) -> 点坐标
    segs = []

    def key(p):
        return (round(p[0], 3), round(p[1], 3))

    def interp(p1, p2, v1, v2):
        t = (level - v1) / (v2 - v1)
        return (p1[0] + t * (p2[0] - p1[0]), p1[1] + t * (p2[1] - p1[1]))

    for y in range(h - 1):
        for x in range(w - 1):
            v = [grid[y, x], grid[y, x + 1], grid[y + 1, x + 1], grid[y + 1, x]]
            pts = [(x, y), (x + 1, y), (x + 1, y + 1), (x, y + 1)]
            case = sum(1 << i for i in range(4) if v[i] >= level)
            if case == 0 or case == 15:
                continue
            cross = []
            for i in range(4):
                j = (i + 1) % 4
                if (v[i] >= level) != (v[j] >= level):
                    cross.append(interp(pts[i], pts[j], v[i], v[j]))
            if len(cross) == 2:
                segs.append((cross[0], cross[1]))
            elif len(cross) == 4:
                segs.append((cross[0], cross[1]))
                segs.append((cross[2], cross[3]))

    # 把线段串成回路
    adj = {}
    for idx, (a, b) in enumerate(segs):
        adj.setdefault(key(a), []).append((idx, key(b), b))
        adj.setdefault(key(b), []).append((idx, key(a), a))

    used = [False] * len(segs)
    loops = []
    for start_idx, (a, b) in enumerate(segs):
        if used[start_idx]:
            continue
        used[start_idx] = True
        loop = [a, b]
        start_key = key(a)
        cur_key = key(b)
        while True:
            nxt = None
            for i, nk, npt in adj.get(cur_key, []):
                if not used[i]:
                    nxt = (i, nk, npt)
                    break
            if nxt is None:
                break
            used[nxt[0]] = True
            loop.append(nxt[2])
            cur_key = nxt[1]
            if cur_key == start_key:
                break
        if len(loop) > 20:
            loops.append(np.array(loop, dtype=float))
    if not loops:
        raise RuntimeError("no contour found")
    return max(loops, key=len)


def resample(pts, n):
    closed = np.vstack([pts, pts[:1]])
    seg = np.linalg.norm(np.diff(closed, axis=0), axis=1)
    s = np.concatenate([[0], np.cumsum(seg)])
    total = s[-1]
    targets = np.linspace(0, total, n, endpoint=False)
    out = []
    for t in targets:
        i = min(np.searchsorted(s, t, side="right") - 1, len(seg) - 1)
        r = 0 if seg[i] == 0 else (t - s[i]) / seg[i]
        out.append(closed[i] * (1 - r) + closed[i + 1] * r)
    return np.array(out)


def to_path(pts, ox, oy):
    n = len(pts)
    q = lambda p: (p[0] - ox, p[1] - oy)
    d = ["M%.2f,%.2f" % q(pts[0])]
    for i in range(n):
        p_1, p0_, p1_, p2_ = pts[(i - 1) % n], pts[i], pts[(i + 1) % n], pts[(i + 2) % n]
        c1 = p0_ + (p1_ - p_1) / 6.0
        c2 = p1_ - (p2_ - p0_) / 6.0
        a, b, c = q(c1), q(c2), q(p1_)
        d.append("C%.2f,%.2f %.2f,%.2f %.2f,%.2f" % (a[0], a[1], b[0], b[1], c[0], c[1]))
    d.append("Z")
    return "".join(d)


def main():
    a = np.array(Image.open(SRC).convert("RGB").crop(CROP)).astype(int)
    mask = (a[:, :, 0] > THRESH) & (a[:, :, 1] > THRESH) & (a[:, :, 2] > THRESH)
    mask = largest_component(mask)

    up = Image.fromarray((mask * 255).astype(np.uint8)).resize(
        (mask.shape[1] * UP, mask.shape[0] * UP), Image.NEAREST
    ).filter(ImageFilter.GaussianBlur(BLUR))
    grid = np.array(up).astype(float) / 255.0

    contour = marching_squares(grid, 0.5) / UP          # 回到原始像素尺度
    pts = resample(contour, N_POINTS)

    xs, ys = pts[:, 0], pts[:, 1]
    w, h = xs.max() - xs.min(), ys.max() - ys.min()
    print("contour pts: %d  shape: %.2f x %.2f  aspect %.3f" % (len(contour), w, h, w / h))
    print("viewport: %.1f x %.1f -> 用整数 %d x %d" % (w, h, round(w), round(h)))
    print()
    print(to_path(pts, xs.min(), ys.min()))
    print()
    # 相对布局尺寸（@2.55 px/dp）
    print("推荐 ImageView: %.2f x %.2f dp" % (w / 2.55, h / 2.55))


if __name__ == "__main__":
    main()
