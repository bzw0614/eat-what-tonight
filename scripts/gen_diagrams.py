#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成「今晚吃什么」验收用系统架构图与 ER 图。

输出：
    docs/diagrams/architecture.png / .svg
    docs/diagrams/er-core.png    / .svg
    docs/diagrams/er-wallet.png  / .svg

依赖：仅 Pillow（仓库自带 Python 运行时已提供）。
图中表 / 字段以 db/schema.sql 为准，改表结构后重新执行即可：

    python scripts/gen_diagrams.py
"""

from __future__ import annotations

import math
import shutil
from pathlib import Path
from xml.sax.saxutils import escape

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "docs" / "diagrams"
FONT_DIR = Path("C:/Windows/Fonts")

# ---------------------------------------------------------------- 调色板
BG = "#FAF7F1"
INK = "#26241F"
MUTED = "#8A8275"
BORDER = "#DCD4C2"
CARD = "#FFFFFF"
LINE = "#6F7E73"
HALO = "#FFFFFF"
GREEN = "#294634"
GREEN_DARK = "#1F3529"
GOLD = "#A8792F"
SOFT = "#F6F2E7"

DOMAIN = {
    "identity": "#3E5A46",
    "food": "#7A6A33",
    "recipe": "#9A5838",
    "plan": "#3A5F76",
    "wallet": "#6C4C7C",
}

MARK = {
    "PK": ("#8B5E14", "#F7E8C6"),
    "FK": ("#2E5A83", "#E2ECF6"),
    "UK": ("#6A4A7E", "#EFE5F4"),
}


# ---------------------------------------------------------------- 字体
_font_cache: dict[tuple[int, bool, bool], ImageFont.FreeTypeFont] = {}


def font(size: int, bold: bool = False, mono: bool = False) -> ImageFont.FreeTypeFont:
    key = (size, bold, mono)
    if key not in _font_cache:
        if mono:
            name = "consolab.ttf" if bold else "consola.ttf"
            _font_cache[key] = ImageFont.truetype(str(FONT_DIR / name), size)
        else:
            name = "msyhbd.ttc" if bold else "msyh.ttc"
            _font_cache[key] = ImageFont.truetype(str(FONT_DIR / name), size, index=0)
    return _font_cache[key]


def text_w(s: str, size: int, bold: bool = False, mono: bool = False) -> float:
    return font(size, bold, mono).getlength(s)


# ---------------------------------------------------------------- 画布
class Canvas:
    """记录绘制指令，再分别渲染为 PNG（2 倍超采样）和 SVG。"""

    def __init__(self, w: int, h: int, bg: str = BG):
        self.w, self.h, self.bg = w, h, bg
        self.ops: list[tuple[str, dict]] = []

    def rect(self, x, y, w, h, fill=None, stroke=None, sw=1.2, r=0, dash=None):
        self.ops.append((
            "rect",
            dict(x=x, y=y, w=w, h=h, fill=fill, stroke=stroke, sw=sw, r=r, dash=dash),
        ))

    def line(self, pts, color=LINE, sw=1.6, dash=None):
        self.ops.append(("line", dict(pts=[tuple(p) for p in pts], color=color, sw=sw, dash=dash)))

    def poly(self, pts, fill, stroke=None, sw=1.0):
        self.ops.append((
            "poly",
            dict(pts=[tuple(p) for p in pts], fill=fill, stroke=stroke, sw=sw),
        ))

    def circle(self, cx, cy, r, fill, stroke=None, sw=1.0):
        self.ops.append(("circle", dict(cx=cx, cy=cy, r=r, fill=fill, stroke=stroke, sw=sw)))

    def text(self, x, y, s, size=12, color=INK, anchor="lm", bold=False, mono=False, opacity=1.0):
        self.ops.append((
            "text",
            dict(x=x, y=y, s=s, size=size, color=color, anchor=anchor,
                 bold=bold, mono=mono, opacity=opacity),
        ))

    # -- 渲染 ------------------------------------------------------
    def render_png(self, path: Path, scale: int = 2):
        img = Image.new("RGB", (self.w * scale, self.h * scale), self.bg)
        d = ImageDraw.Draw(img)
        for kind, a in self.ops:
            if kind == "rect":
                box = [a["x"] * scale, a["y"] * scale,
                       (a["x"] + a["w"]) * scale, (a["y"] + a["h"]) * scale]
                width = max(1, int(round(a["sw"] * scale))) if a["stroke"] else 0
                if a["r"]:
                    d.rounded_rectangle(box, radius=a["r"] * scale, fill=a["fill"],
                                        outline=a["stroke"], width=width)
                else:
                    d.rectangle(box, fill=a["fill"], outline=a["stroke"], width=width)
            elif kind == "line":
                pts = [(p[0] * scale, p[1] * scale) for p in a["pts"]]
                width = max(1, int(round(a["sw"] * scale)))
                if a["dash"]:
                    for seg in dash_segments(pts, a["dash"][0] * scale, a["dash"][1] * scale):
                        d.line(seg, fill=a["color"], width=width)
                elif len(pts) > 1:
                    d.line(pts, fill=a["color"], width=width, joint="curve")
            elif kind == "poly":
                pts = [(p[0] * scale, p[1] * scale) for p in a["pts"]]
                d.polygon(pts, fill=a["fill"])
                if a["stroke"]:
                    d.line(pts + [pts[0]], fill=a["stroke"],
                           width=max(1, int(round(a["sw"] * scale))))
            elif kind == "circle":
                box = [(a["cx"] - a["r"]) * scale, (a["cy"] - a["r"]) * scale,
                       (a["cx"] + a["r"]) * scale, (a["cy"] + a["r"]) * scale]
                width = max(1, int(round(a["sw"] * scale))) if a["stroke"] else 0
                d.ellipse(box, fill=a["fill"], outline=a["stroke"], width=width)
            elif kind == "text":
                f = font(int(round(a["size"] * scale)), a["bold"], a["mono"])
                fill = a["color"]
                if a["opacity"] < 1.0:
                    fill = blend(fill, self.bg, a["opacity"])
                d.text((a["x"] * scale, a["y"] * scale), a["s"], font=f, fill=fill, anchor=a["anchor"])
        path.parent.mkdir(parents=True, exist_ok=True)
        img.save(path, "PNG", optimize=True)

    def render_svg(self, path: Path):
        out = [
            '<?xml version="1.0" encoding="UTF-8"?>',
            f'<svg xmlns="http://www.w3.org/2000/svg" width="{self.w}" height="{self.h}" '
            f'viewBox="0 0 {self.w} {self.h}">',
            f'<rect width="{self.w}" height="{self.h}" fill="{self.bg}"/>',
        ]
        for kind, a in self.ops:
            if kind == "rect":
                attrs = [f'x="{a["x"]}"', f'y="{a["y"]}"', f'width="{a["w"]}"', f'height="{a["h"]}"']
                if a["r"]:
                    attrs.append(f'rx="{a["r"]}"')
                attrs.append(f'fill="{a["fill"] or "none"}"')
                if a["stroke"]:
                    attrs += [f'stroke="{a["stroke"]}"', f'stroke-width="{a["sw"]}"']
                if a["dash"]:
                    attrs.append(f'stroke-dasharray="{a["dash"][0]} {a["dash"][1]}"')
                out.append(f'<rect {" ".join(attrs)}/>')
            elif kind == "line":
                pts = " ".join(f"{p[0]},{p[1]}" for p in a["pts"])
                dash = f' stroke-dasharray="{a["dash"][0]} {a["dash"][1]}"' if a["dash"] else ""
                out.append(
                    f'<polyline points="{pts}" fill="none" stroke="{a["color"]}" '
                    f'stroke-width="{a["sw"]}" stroke-linecap="round" stroke-linejoin="round"{dash}/>'
                )
            elif kind == "poly":
                pts = " ".join(f"{p[0]},{p[1]}" for p in a["pts"])
                stroke = f' stroke="{a["stroke"]}" stroke-width="{a["sw"]}"' if a["stroke"] else ""
                out.append(f'<polygon points="{pts}" fill="{a["fill"]}"{stroke}/>')
            elif kind == "circle":
                stroke = f' stroke="{a["stroke"]}" stroke-width="{a["sw"]}"' if a["stroke"] else ""
                out.append(
                    f'<circle cx="{a["cx"]}" cy="{a["cy"]}" r="{a["r"]}" fill="{a["fill"]}"{stroke}/>'
                )
            elif kind == "text":
                anchor = {"lm": "start", "mm": "middle", "rm": "end"}[a["anchor"]]
                family = ("Consolas, 'Courier New', monospace" if a["mono"]
                          else "'Microsoft YaHei', 'Segoe UI', sans-serif")
                weight = ' font-weight="700"' if a["bold"] else ""
                opacity = f' fill-opacity="{a["opacity"]}"' if a["opacity"] < 1.0 else ""
                out.append(
                    f'<text x="{a["x"]}" y="{a["y"]}" font-size="{a["size"]}" fill="{a["color"]}" '
                    f'text-anchor="{anchor}" dominant-baseline="central" '
                    f'font-family="{family}"{weight}{opacity}>{escape(a["s"])}</text>'
                )
        out.append("</svg>")
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text("\n".join(out), encoding="utf-8")


def dash_segments(pts, on, off):
    """把折线切成虚线段（渲染尺度）。"""
    segs = []
    drawing, remaining = True, on
    for i in range(len(pts) - 1):
        (x1, y1), (x2, y2) = pts[i], pts[i + 1]
        length = math.hypot(x2 - x1, y2 - y1)
        if length == 0:
            continue
        ux, uy = (x2 - x1) / length, (y2 - y1) / length
        pos = 0.0
        while pos < length:
            step = min(remaining, length - pos)
            if drawing:
                segs.append([(x1 + ux * pos, y1 + uy * pos),
                             (x1 + ux * (pos + step), y1 + uy * (pos + step))])
            pos += step
            remaining -= step
            if remaining <= 1e-6:
                drawing = not drawing
                remaining = on if drawing else off
    return segs


def blend(color: str, bg: str, alpha: float) -> str:
    def rgb(c):
        c = c.lstrip("#")
        return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4))
    fg, bk = rgb(color), rgb(bg)
    return "#%02X%02X%02X" % tuple(round(f * alpha + b * (1 - alpha)) for f, b in zip(fg, bk))


# ---------------------------------------------------------------- 通用组件
def card(cv: Canvas, x, y, w, h, title, lines, accent=GREEN, tag=None, title_size=13.5):
    cv.rect(x, y, w, h, fill=CARD, stroke=BORDER, sw=1.2, r=10)
    cv.rect(x, y, 4, h, fill=accent, r=2)
    cv.text(x + 16, y + 21, title, size=title_size, bold=True, color=GREEN_DARK)
    if tag:
        tw = text_w(tag, 10.5) + 14
        cv.rect(x + w - tw - 12, y + 11, tw, 20, fill=SOFT, r=10)
        cv.text(x + w - tw - 5, y + 21, tag, size=10.5, color=GOLD)
    if lines:
        cv.line([(x + 16, y + 37), (x + w - 14, y + 37)], color="#EDE7D8", sw=1)
    for i, line in enumerate(lines):
        ly = y + 55 + i * 22
        cv.circle(x + 19, ly, 2.1, fill=accent)
        cv.text(x + 30, ly, line, size=11.5, color="#4A463C")


def arrow(cv: Canvas, pts, label=None, label_at=None, color=LINE, sw=1.8, dash=None,
          head=True, label_size=10.5, label_dx=0, label_dy=-13):
    cv.line(pts, color=HALO, sw=sw + 3.4)
    cv.line(pts, color=color, sw=sw, dash=dash)
    if head:
        (x1, y1), (x2, y2) = pts[-2], pts[-1]
        ang = math.atan2(y2 - y1, x2 - x1)
        size = 8.5
        p1 = (x2 - size * math.cos(ang - 0.42), y2 - size * math.sin(ang - 0.42))
        p2 = (x2 - size * math.cos(ang + 0.42), y2 - size * math.sin(ang + 0.42))
        cv.poly([(x2, y2), p1, p2], fill=color)
    if label:
        if label_at is None:
            label_at = (pts[len(pts) // 2] if len(pts) > 2
                        else ((pts[0][0] + pts[1][0]) / 2, (pts[0][1] + pts[1][1]) / 2))
        label_bg(cv, label_at[0] + label_dx, label_at[1] + label_dy, label, label_size, color)


def label_bg(cv: Canvas, x, y, s, size=10.5, color="#5E6C62", anchor="mm"):
    w = text_w(s, size) + 10
    cv.rect(x - w / 2, y - size * 0.78, w, size * 1.56, fill=HALO, r=size * 0.45)
    cv.text(x, y, s, size=size, color=color, anchor=anchor)


def chip(cv: Canvas, x, y, w, h, name, desc, accent=GREEN):
    cv.rect(x, y, w, h, fill="#FBF8EF", stroke="#E7DEC9", sw=1, r=7)
    cv.rect(x, y, 3, h, fill=accent, r=1.5)
    cv.text(x + 12, y + 15, name, size=11.5, bold=True, color=GREEN_DARK)
    cv.text(x + 12, y + 31, desc, size=9.8, color=MUTED)


# ---------------------------------------------------------------- ER 组件
ROW_H = 23
HEAD_H = 32


def table_height(rows) -> int:
    return HEAD_H + len(rows) * ROW_H + 9


def draw_table(cv: Canvas, t):
    x, y, w = t["x"], t["y"], t["w"]
    h = table_height(t["rows"])
    t["h"] = h
    color = DOMAIN[t["domain"]]
    cv.rect(x, y, w, h, fill=CARD, stroke="#D5CCB8", sw=1.2, r=9)
    cv.rect(x, y, w, HEAD_H, fill=color, r=9)
    cv.rect(x, y + HEAD_H / 2, w, HEAD_H / 2, fill=color)
    name = t["name"]
    cv.text(x + 12, y + HEAD_H / 2, name, size=12.5, bold=True, color="#FFFFFF", mono=True)
    nx = x + 12 + text_w(name, 12.5, bold=True, mono=True) + 8
    cv.text(nx, y + HEAD_H / 2 + 0.5, t["zh"], size=10.8, color="#FFFFFF", opacity=0.86)

    for i, (kind, col, typ) in enumerate(t["rows"]):
        ry = y + HEAD_H + i * ROW_H
        if i % 2 == 1:
            cv.rect(x + 1, ry, w - 2, ROW_H, fill="#FBF9F3")
        if kind in MARK:
            fg, bg = MARK[kind]
            bw = 27
            cv.rect(x + 9, ry + 4.5, bw, 14, fill=bg, r=4)
            cv.text(x + 9 + bw / 2, ry + 11.8, kind, size=8.5, bold=True, color=fg, anchor="mm")
        cv.text(x + 45, ry + ROW_H / 2, col, size=11.2, color=INK, mono=True)
        cv.text(x + w - 11, ry + ROW_H / 2, typ, size=9.2, color="#A59D8D", anchor="rm", mono=True)


def crow_foot(cv: Canvas, p, direction, color=LINE, sw=1.5):
    dx, dy = direction
    length = math.hypot(dx, dy) or 1
    ux, uy = dx / length, dy / length
    px, py = -uy, ux
    base = (p[0] - ux * 11, p[1] - uy * 11)
    for spread in (-4.5, 0, 4.5):
        cv.line([p, (base[0] + px * spread, base[1] + py * spread)], color=color, sw=sw)


def fk_edge(cv: Canvas, pts, dash=None, color=LINE, sw=1.5, foot=True):
    pts = [tuple(p) for p in pts]
    cv.line(pts, color=HALO, sw=sw + 3.2)
    cv.line(pts, color=color, sw=sw, dash=dash)
    if foot:
        crow_foot(cv, pts[-1], (pts[-1][0] - pts[-2][0], pts[-1][1] - pts[-2][1]), color, sw)


def anchor(t, side, offset=0.5):
    x, y, w, h = t["x"], t["y"], t["w"], t["h"]
    if side == "top":
        return (x + w * offset, y)
    if side == "bottom":
        return (x + w * offset, y + h)
    if side == "left":
        return (x, y + h * offset)
    return (x + w, y + h * offset)


def er_legend(cv: Canvas, x, y, w, h, extra_lines=()):
    cv.rect(x, y, w, h, fill="#FFFDF7", stroke=BORDER, sw=1.2, r=10)
    cv.text(x + 18, y + 24, "图例", size=13, bold=True, color=GREEN_DARK)

    cv.rect(x + 18, y + 44, 27, 14, fill=MARK["PK"][1], r=4)
    cv.text(x + 31.5, y + 51.4, "PK", size=8.5, bold=True, color=MARK["PK"][0], anchor="mm")
    cv.text(x + 52, y + 51.4, "主键", size=10.5, color="#55503F")

    cv.rect(x + 108, y + 44, 27, 14, fill=MARK["FK"][1], r=4)
    cv.text(x + 121.5, y + 51.4, "FK", size=8.5, bold=True, color=MARK["FK"][0], anchor="mm")
    cv.text(x + 142, y + 51.4, "外键（箭头指向父表）", size=10.5, color="#55503F")

    cv.rect(x + 18, y + 68, 27, 14, fill=MARK["UK"][1], r=4)
    cv.text(x + 31.5, y + 75.4, "UK", size=8.5, bold=True, color=MARK["UK"][0], anchor="mm")
    cv.text(x + 52, y + 75.4, "唯一键（含联合唯一）", size=10.5, color="#55503F")

    cv.line([(x + 18, y + 100), (x + 70, y + 100)], color=LINE, sw=1.7)
    crow_foot(cv, (x + 70, y + 100), (1, 0), LINE, 1.5)
    cv.text(x + 82, y + 100, "1 : N 外键关联，箭头端为「多」", size=10.5, color="#55503F")

    for i, line in enumerate(extra_lines):
        cv.text(x + 18, y + 128 + i * 19, line, size=10.2, color=MUTED)


# ---------------------------------------------------------------- 架构图
def build_architecture():
    cv = Canvas(1780, 1300)
    cv.text(60, 46, "「今晚吃什么」系统架构图", size=27, bold=True, color=GREEN_DARK)
    cv.text(60, 82,
            "单体 Spring Boot 3.3.5（Java 17）+ MySQL 8（阿里云 RDS）+ 可选 Redis 7"
            " · 微信小程序（uni-app 3 / Vue 3.4 / TDesign UniApp 1.0）",
            size=12.5, color=MUTED)

    # 客户端
    card(cv, 60, 118, 760, 172,
         "微信小程序 · uni-app / Vue 3 / TDesign UniApp",
         ["11 个页面 · 4 个 tabBar（今天 / 选菜 / 冰箱 / 我们）",
          "utils/request.js：统一 baseURL、JWT、401 重登、错误 toast",
          "store/user.js：reactive 单例（不引入 Pinia）",
          "TDesign easycom：t-button / t-cell / t-dialog / t-stepper",
          "订阅授权、拍照/相册上传封面、下拉刷新"],
         tag="mp-weixin")

    arrow(cv, [(440, 290), (440, 352)], label="HTTPS · JSON · Authorization: Bearer <JWT>",
          label_at=(440, 321), label_dy=0)

    # 接入层
    card(cv, 60, 352, 760, 140, "Nginx 1.27 · TLS 终止与静态资源",
         ["80 → 308 跳转 443；TLS 1.2 / 1.3",
          "/api/ → backend:8080（透传 X-Forwarded-For / X-Real-IP）",
          "/uploads/ → /data/uploads 只读静态，30 天缓存",
          "client_max_body_size 6m"],
         accent=GOLD, tag="接入层")

    arrow(cv, [(440, 492), (440, 552)], label="/api/v1/*", label_at=(440, 522), label_dy=0)

    # 应用层
    ax, ay, aw, ah = 60, 552, 760, 500
    cv.rect(ax, ay, aw, ah, fill="#FFFDF6", stroke="#CFC6AF", sw=1.4, r=12)
    cv.rect(ax, ay, aw, 42, fill="#EDF1E8", r=12)
    cv.rect(ax, ay + 21, aw, 21, fill="#EDF1E8")
    cv.text(ax + 20, ay + 21, "Spring Boot 3.3.5 单体应用（Java 17）", size=14.5, bold=True, color=GREEN_DARK)
    cv.text(ax + aw - 20, ay + 21, "无状态 · 可水平扩展", size=10, color=GREEN, anchor="rm")

    cv.rect(ax + 16, ay + 54, aw - 32, 34, fill="#F4F1E4", r=7)
    cv.text(ax + 26, ay + 71,
            "接入：AuthInterceptor（JWT HS256）· RequestIdFilter · GlobalExceptionHandler · ApiResponse / ErrorCode",
            size=10, color="#5B5546")

    modules = [
        ("auth 登录鉴权", "code2Session · JWT 签发"),
        ("user / space 用户与空间", "2 人上限 · 邀请码加入"),
        ("ingredient 空间食材", "21 种默认 · 单位固定"),
        ("recipe 菜谱", "分类 / 配方 / 有序步骤"),
        ("mealplan 晚餐计划", "DRAFT → CONFIRMED → COMPLETED"),
        ("shopping 采购清单", "数量合并 · 幂等生成"),
        ("fridge 冰箱", "冷藏/冷冻 · 临期推荐"),
        ("wallet 积分卡券", "已建表 · 脚手架未验收"),
        ("upload 封面", "Multipart → JPEG 重编码"),
        ("health 健康检查", "DB 探活 · 公开接口"),
    ]
    for i, (name, desc) in enumerate(modules):
        col, row = i % 2, i // 2
        chip(cv, ax + 16 + col * 356, ay + 100 + row * 54, 340, 46, name, desc)

    cv.rect(ax + 16, ay + 380, aw - 32, 34, fill="#F4F1E4", r=7)
    cv.text(ax + 26, ay + 397,
            "支撑：MyBatis-Plus 3.5.7 · CacheService（cache-aside）· RateLimiter（Lua）· Jackson · ImageIO · Lombok",
            size=10, color="#5B5546")
    cv.text(ax + 26, ay + 436,
            "分层：Controller（校验/响应）→ Service（用例/事务/权限）→ Domain（纯计算）→ Mapper（SQL）",
            size=10, color=MUTED)
    cv.text(ax + 26, ay + 458,
            "事务：多表写入 @Transactional(rollbackFor = Exception.class)；跨功能调用 Service 而非 Mapper",
            size=10, color=MUTED)

    # 右侧
    card(cv, 860, 118, 400, 172, "微信开放接口（外部）",
         ["code2Session：code 换 openid",
          "session_key 不落库、不返回前端",
          "订阅消息：劳动确认 / 卡券接受 / 结算",
          "发送失败仍保留站内通知"],
         accent="#3E7C6A", tag="外部")

    card(cv, 1300, 118, 420, 172, "部署形态",
         ["Docker Compose：backend + nginx + redis",
          "backend：eclipse-temurin:17-jre",
          "JVM：-XX:MaxRAMPercentage=75",
          "仅暴露 80/443，MySQL 用外部 RDS",
          "健康检查：/api/v1/health"],
         accent=GOLD, tag="运维")

    card(cv, 860, 320, 400, 300, "关键机制",
         ["JWT 无状态：sub = userId，不含 spaceId",
          "空间归属每次请求由 DB 推导",
          "租户隔离：查询全部带 space_id",
          "跨空间访问统一返回 40401",
          "并发：meal_plan.version 乐观锁（40904）",
          "清单：UNIQUE(plan_id) + 行锁 + upsert",
          "缓存/限流：Redis 故障放行并回源",
          "写后 deleteAfterCommit，避免脏缓存"],
         accent="#3A5F76")

    card(cv, 1300, 320, 420, 300, "边界与非目标",
         ["不引入：微服务 / 网关 / Kafka / ES",
          "不引入：Nacos / Seata / ShardingSphere",
          "前端不引入：Pinia / axios / TypeScript",
          "测试不用 H2，使用真实 MySQL 测试库",
          "图片只做 JPEG 重编码，不做裁剪 / 多图",
          "一人一空间，不做退出空间 / 多空间",
          "一个空间最多 2 人，不预置菜谱"],
         accent="#8A6A3A")

    arrow(cv, [(820, 660), (844, 660), (844, 210), (860, 210)], color="#3E7C6A")

    # 请求链路
    cx, cy, cw, ch = 860, 660, 860, 380
    cv.rect(cx, cy, cw, ch, fill="#FFFDF7", stroke=BORDER, sw=1.2, r=10)
    cv.text(cx + 20, cy + 26, "典型请求链路", size=13.5, bold=True, color=GREEN_DARK)
    steps = [
        ("1", "uni.login() 取 code → POST /api/v1/auth/login"),
        ("2", "后端 code2Session → 查/建 user → 查成员关系得 spaceId"),
        ("3", "签发 JWT（HS256，7 天）→ 小程序 storage 保存"),
        ("4", "业务请求带 Bearer → AuthInterceptor 验签并写入 UserContext"),
        ("5", "Controller → Service(@Transactional) → Mapper → MySQL"),
        ("6", "统一 ApiResponse{code,message,data,requestId,timestamp} 返回"),
    ]
    for i, (num, text) in enumerate(steps):
        sy = cy + 52 + i * 52
        cv.circle(cx + 34, sy + 12, 12, fill="#E9EFE4", stroke="#B9C8B4", sw=1)
        cv.text(cx + 34, sy + 12, num, size=11, bold=True, color=GREEN, anchor="mm")
        cv.text(cx + 56, sy + 12, text, size=10.8, color="#4A463C")
        if i < len(steps) - 1:
            cv.line([(cx + 34, sy + 26), (cx + 34, sy + 40)], color="#C9D3C3", sw=1.4)

    # 数据层
    card(cv, 60, 1100, 520, 130, "MySQL 8.0.30+（阿里云 RDS）",
         ["22 张表 · InnoDB · utf8mb4_0900_ai_ci",
          "唯一键 / CHECK / 复合外键保证一致性",
          "应用账号只授予 dinner_plan 的 DML 权限"],
         accent="#3A5F76", tag="事实源")

    card(cv, 620, 1100, 420, 130, "Redis 7（可选）",
         ["成员缓存 · 分类/食材列表缓存",
          "登录 / 邀请码限流（Lua 固定窗口）",
          "连续天数 bitmap；故障自动回源 MySQL"],
         accent="#8A4B4B", tag="加速层")

    card(cv, 1080, 1100, 640, 130, "本地磁盘卷 uploads",
         ["APP_UPLOAD_DIR → /data/uploads（容器挂载）",
          "recipes/{spaceId}/{yyyymmdd}/{uuid}.jpg，DB 只存相对路径",
          "Nginx /uploads/ 只读访问；必须与数据库一起备份"],
         accent="#7A6A33", tag="持久化")

    arrow(cv, [(300, 1052), (300, 1100)], label="JDBC / HikariCP（最多 5 连接）",
          label_at=(300, 1076), label_dy=0)
    arrow(cv, [(830, 1052), (830, 1100)], label="缓存 / 限流（可选）",
          label_at=(830, 1076), label_dy=0)
    arrow(cv, [(760, 1052), (1100, 1100)], label="写 JPEG",
          label_at=(980, 1072), label_dy=0)
    return cv


# ---------------------------------------------------------------- ER：核心业务
def build_er_core():
    cv = Canvas(1780, 1290)
    cv.text(60, 46, "ER 图 · 核心业务域（13 张表）", size=25, bold=True, color=GREEN_DARK)
    cv.text(60, 80,
            "身份与空间、空间食材与冰箱、菜谱、晚餐计划与采购清单；仅列验收关注的主键 / 外键 / 关键字段，完整定义见 db/schema.sql",
            size=11.5, color=MUTED)

    T = {}

    def put(key, name, zh, domain, x, y, rows, w=300):
        T[key] = dict(name=name, zh=zh, domain=domain, x=x, y=y, w=w, rows=rows)

    put("app_user", "app_user", "用户", "identity", 60, 110, [
        ("PK", "id", "BIGINT"),
        ("UK", "openid", "VARCHAR(64)"),
        ("", "nickname", "VARCHAR(32)"),
        ("", "avatar_url", "VARCHAR(512)"),
        ("", "created_at", "DATETIME"),
    ])
    put("space", "couple_space", "双人空间", "identity", 400, 110, [
        ("PK", "id", "BIGINT"),
        ("UK", "invite_code", "CHAR(6)"),
        ("", "name", "VARCHAR(32)"),
        ("", "member_count", "TINYINT"),
        ("", "created_at", "DATETIME"),
    ])
    put("member", "couple_space_member", "空间成员", "identity", 60, 390, [
        ("PK", "id", "BIGINT"),
        ("FK", "space_id", "→ couple_space"),
        ("FK", "user_id", "→ app_user"),
        ("", "member_role", "VARCHAR(16)"),
        ("", "joined_at", "DATETIME"),
    ])
    put("ingredient", "ingredient", "空间食材", "food", 400, 390, [
        ("PK", "id", "BIGINT"),
        ("FK", "space_id", "→ couple_space"),
        ("UK", "name", "VARCHAR(32)"),
        ("", "category", "VARCHAR(16)"),
        ("", "unit", "VARCHAR(8)"),
        ("", "is_pantry", "TINYINT(1)"),
    ])
    put("fridge", "fridge_item", "冰箱库存", "food", 740, 390, [
        ("PK", "id", "BIGINT"),
        ("FK", "space_id", "→ couple_space"),
        ("FK", "ingredient_id", "→ ingredient"),
        ("", "zone", "VARCHAR(16)"),
        ("", "quantity", "DECIMAL(10,2)"),
        ("", "expiry_date", "DATE"),
    ])
    put("category", "recipe_category", "菜谱分类", "recipe", 1080, 390, [
        ("PK", "id", "BIGINT"),
        ("FK", "space_id", "→ couple_space"),
        ("UK", "name", "VARCHAR(16)"),
        ("", "sort", "INT"),
    ])
    put("plan", "meal_plan", "晚餐计划", "plan", 1420, 390, [
        ("PK", "id", "BIGINT"),
        ("FK", "space_id", "→ couple_space"),
        ("UK", "plan_date", "DATE"),
        ("", "servings", "TINYINT"),
        ("", "status", "VARCHAR(16)"),
        ("", "version", "INT"),
    ])

    put("ri", "recipe_ingredient", "菜谱配方", "recipe", 400, 670, [
        ("PK", "id", "BIGINT"),
        ("FK", "recipe_id", "→ recipe"),
        ("FK", "ingredient_id", "→ ingredient"),
        ("", "quantity", "DECIMAL(10,2)"),
        ("", "sort", "INT"),
    ])
    put("recipe", "recipe", "菜谱", "recipe", 740, 670, [
        ("PK", "id", "BIGINT"),
        ("FK", "space_id", "→ couple_space"),
        ("FK", "category_id", "→ recipe_category"),
        ("", "name", "VARCHAR(64)"),
        ("", "base_servings", "TINYINT"),
        ("", "status", "VARCHAR(16)"),
    ])
    put("mpi", "meal_plan_item", "计划菜品", "plan", 1080, 670, [
        ("PK", "id", "BIGINT"),
        ("FK", "plan_id", "→ meal_plan"),
        ("FK", "recipe_id", "→ recipe"),
        ("", "sort", "INT"),
    ])
    put("list", "shopping_list", "采购清单", "plan", 1420, 670, [
        ("PK", "id", "BIGINT"),
        ("FK", "space_id", "→ couple_space"),
        ("UK", "plan_id", "→ meal_plan"),
        ("", "status", "VARCHAR(16)"),
        ("", "plan_version", "INT"),
    ])
    put("step", "recipe_step", "烹饪步骤", "recipe", 740, 950, [
        ("PK", "id", "BIGINT"),
        ("FK", "recipe_id", "→ recipe"),
        ("UK", "step_no", "SMALLINT"),
        ("", "content", "VARCHAR(500)"),
    ])
    put("sli", "shopping_list_item", "清单项", "plan", 1420, 950, [
        ("PK", "id", "BIGINT"),
        ("FK", "list_id", "→ shopping_list"),
        ("FK", "ingredient_id", "→ ingredient"),
        ("", "required_qty", "DECIMAL(10,2)"),
        ("", "status", "VARCHAR(16)"),
        ("", "skip_reason", "VARCHAR(16)"),
    ])

    for t in T.values():
        t["h"] = table_height(t["rows"])

    # 空间总线
    bus_y = 330
    bus_end = 1752
    drops = [anchor(T[k], "top", 0.5)[0] for k in ("member", "ingredient", "fridge", "category", "plan")]
    riser = anchor(T["space"], "bottom", 0.5)[0]
    cv.line([(riser, T["space"]["y"] + T["space"]["h"]), (riser, bus_y)], color=HALO, sw=4.6)
    cv.line([(riser, T["space"]["y"] + T["space"]["h"]), (riser, bus_y)], color=LINE, sw=1.5)
    cv.line([(drops[0], bus_y), (bus_end, bus_y)], color=HALO, sw=4.6)
    cv.line([(drops[0], bus_y), (bus_end, bus_y)], color=LINE, sw=1.5)
    label_bg(cv, (drops[1] + drops[2]) / 2, bus_y - 13,
             "space_id → couple_space（1 : N）", 9.8)

    for k in ("member", "ingredient", "fridge", "category", "plan"):
        tx = anchor(T[k], "top", 0.5)[0]
        fk_edge(cv, [(tx, bus_y), (tx, T[k]["y"])])

    # 空间 → 菜谱：走 3/4 列之间的通道
    rx = anchor(T["recipe"], "top", 0.5)[0]
    fk_edge(cv, [(1058, bus_y), (1058, 640), (rx, 640), (rx, T["recipe"]["y"])])
    # 空间 → 采购清单：走最右侧外边
    fk_edge(cv, [(bus_end, bus_y), (bus_end, 745), anchor(T["list"], "right", 0.5)])

    # 其余外键
    fk_edge(cv, [anchor(T["app_user"], "left", 0.45), (42, 180), (42, 468),
                 anchor(T["member"], "left", 0.5)])
    fk_edge(cv, [anchor(T["ingredient"], "right", 0.5), anchor(T["fridge"], "left", 0.5)])
    fk_edge(cv, [anchor(T["ingredient"], "bottom", 0.5), anchor(T["ri"], "top", 0.5)])
    fk_edge(cv, [anchor(T["category"], "bottom", 0.35), (1185, 600),
                 (anchor(T["recipe"], "top", 0.72)[0], 600), anchor(T["recipe"], "top", 0.72)])
    # 菜谱 → 配方：从菜谱底部下行，避开配方表本体
    fk_edge(cv, [anchor(T["recipe"], "bottom", 0.35), (845, 900), (390, 900),
                 (390, 751), anchor(T["ri"], "left", 0.5)])
    fk_edge(cv, [anchor(T["recipe"], "bottom", 0.62), anchor(T["step"], "top", 0.62)])
    fk_edge(cv, [(1040, 740), (1080, 740)])
    fk_edge(cv, [anchor(T["plan"], "bottom", 0.3), (1510, 648), (1245, 648),
                 anchor(T["mpi"], "top", 0.55)])
    fk_edge(cv, [anchor(T["plan"], "bottom", 0.5), anchor(T["list"], "top", 0.5)])
    fk_edge(cv, [anchor(T["list"], "bottom", 0.5), anchor(T["sli"], "top", 0.5)])
    # 清单项 → 食材：沿底部绕行
    fk_edge(cv, [anchor(T["sli"], "bottom", 0.35), (1540, 1182), (372, 1182),
                 (372, 540), anchor(T["ingredient"], "left", 0.5)])

    for t in T.values():
        draw_table(cv, t)

    # 左下空白区：核心约束说明
    kx, ky, kw, kh = 60, 670, 300, 272
    cv.rect(kx, ky, kw, kh, fill="#FFFDF7", stroke=BORDER, sw=1.2, r=10)
    cv.text(kx + 18, ky + 24, "核心约束（验收要点）", size=12.5, bold=True, color=GREEN_DARK)
    constraints = [
        "1 个用户最多属于 1 个空间",
        "1 个空间最多 2 人（CHECK）",
        "食材名在空间内唯一",
        "冰箱一种食材一行，zone 表存放区",
        "每天最多 1 份计划（space + date）",
        "1 份计划最多 1 张清单",
        "plan.version ≠ list.plan_version 即 stale",
        "菜谱分类必须属于同一空间（复合外键）",
    ]
    for i, s in enumerate(constraints):
        cy = ky + 52 + i * 27
        cv.circle(kx + 22, cy, 2.2, fill=DOMAIN["plan"])
        cv.text(kx + 32, cy, s, size=10.4, color="#4A463C")

    er_legend(cv, 1080, 100, 640, 185, [
        "表头颜色对应业务域：绿=身份/空间　黄=食材　橙=菜谱　蓝=计划/清单",
        "本图 space_id 外键均指向 couple_space，ON DELETE CASCADE",
    ])
    cv.text(60, 1208,
            "约束要点：ingredient UNIQUE(space_id,name) · fridge_item UNIQUE(space_id,ingredient_id)"
            " · meal_plan UNIQUE(space_id,plan_date) · shopping_list UNIQUE(plan_id) · recipe(space_id,category_id) 复合外键",
            size=10, color=MUTED)
    cv.text(60, 1232,
            "联合唯一：couple_space_member(user_id) · recipe_category(space_id,name) · recipe_ingredient(recipe_id,ingredient_id)"
            " · recipe_step(recipe_id,step_no) · meal_plan_item(plan_id,recipe_id) · shopping_list_item(list_id,ingredient_id)",
            size=10, color=MUTED)
    cv.text(60, 1256,
            "状态：meal_plan DRAFT → CONFIRMED → COMPLETED · shopping_list ACTIVE/DONE"
            " · 清单项 PENDING/PURCHASED/SKIPPED（SKIPPED 需 skip_reason）· recipe / ingredient ENABLED/DISABLED",
            size=10, color=MUTED)
    return cv


# ---------------------------------------------------------------- ER：积分卡券域
def build_er_wallet():
    cv = Canvas(1780, 1035)
    cv.text(60, 46, "ER 图 · 激励域（积分 / 卡券 / 通知，11 张表）", size=25, bold=True, color=GREEN_DARK)
    cv.text(60, 80,
            "app_user 与 couple_space 为共享父表；daily_chore 记录劳动，point_* 为积分账本，user_coupon 为卡券生命周期，notification 为站内通知",
            size=11.5, color=MUTED)

    T = {}

    def put(key, name, zh, domain, x, y, rows, w=300):
        T[key] = dict(name=name, zh=zh, domain=domain, x=x, y=y, w=w, rows=rows)

    put("user", "app_user", "用户", "identity", 60, 110, [
        ("PK", "id", "BIGINT"),
        ("UK", "openid", "VARCHAR(64)"),
        ("", "nickname", "VARCHAR(32)"),
        ("", "created_at", "DATETIME"),
    ])
    put("space", "couple_space", "双人空间", "identity", 400, 110, [
        ("PK", "id", "BIGINT"),
        ("UK", "invite_code", "CHAR(6)"),
        ("", "member_count", "TINYINT"),
        ("", "created_at", "DATETIME"),
    ])
    put("chore", "daily_chore", "每日劳动", "wallet", 60, 390, [
        ("PK", "id", "BIGINT"),
        ("FK", "space_id", "→ couple_space"),
        ("FK", "user_id", "→ app_user"),
        ("FK", "confirmer_user_id", "→ app_user"),
        ("UK", "action_type", "VARCHAR(16)"),
        ("", "action_date", "DATE"),
        ("", "status", "VARCHAR(24)"),
        ("", "total_points", "INT"),
    ])
    put("account", "point_account", "积分账户", "wallet", 400, 390, [
        ("PK", "user_id", "→ app_user"),
        ("FK", "space_id", "→ couple_space"),
        ("", "balance", "INT"),
        ("", "total_earned", "BIGINT"),
        ("", "total_spent", "BIGINT"),
        ("", "version", "INT"),
    ])
    put("tx", "point_transaction", "积分流水", "wallet", 740, 390, [
        ("PK", "id", "BIGINT"),
        ("FK", "space_id", "→ couple_space"),
        ("FK", "user_id", "→ app_user"),
        ("UK", "entry_type", "VARCHAR(32)"),
        ("", "amount", "INT"),
        ("", "balance_after", "INT"),
        ("", "biz_type / group_no", "VARCHAR/CHAR"),
    ])
    put("coupon", "user_coupon", "用户卡券", "wallet", 1080, 390, [
        ("PK", "id", "BIGINT"),
        ("FK", "space_id", "→ couple_space"),
        ("FK", "owner_user_id", "→ app_user"),
        ("FK", "coupon_type_id", "→ coupon_type"),
        ("FK", "counterparty_user_id", "→ app_user"),
        ("UK", "request_no", "VARCHAR(64)"),
        ("", "status", "VARCHAR(24)"),
        ("", "points_cost", "INT"),
        ("", "version", "INT"),
    ])
    put("notice", "notification", "站内通知", "wallet", 1420, 390, [
        ("PK", "id", "BIGINT"),
        ("FK", "space_id", "→ couple_space"),
        ("FK", "recipient_user_id", "→ app_user"),
        ("", "type", "VARCHAR(32)"),
        ("", "biz_type", "VARCHAR(32)"),
        ("", "status", "VARCHAR(16)"),
        ("", "scheduled_at", "DATETIME"),
    ])

    put("rule", "point_rule", "基础积分规则", "wallet", 60, 720, [
        ("PK", "action_type", "VARCHAR(16)"),
        ("", "base_points", "INT"),
        ("", "long_streak_after_days", "INT"),
        ("", "long_streak_extra_points", "INT"),
    ])
    put("bonus", "point_streak_bonus", "连续奖励", "wallet", 400, 720, [
        ("PK", "id", "BIGINT"),
        ("UK", "action_type", "VARCHAR(16)"),
        ("", "streak_day", "INT"),
        ("", "bonus_points", "INT"),
    ])
    put("ctype", "coupon_type", "卡券类型", "wallet", 740, 720, [
        ("PK", "id", "BIGINT"),
        ("UK", "code", "VARCHAR(32)"),
        ("", "name", "VARCHAR(32)"),
        ("", "points_price", "INT"),
        ("", "status", "VARCHAR(16)"),
    ])
    put("sub", "wechat_subscription", "订阅授权", "wallet", 1080, 720, [
        ("PK", "id", "BIGINT"),
        ("FK", "user_id", "→ app_user"),
        ("UK", "template_id", "VARCHAR(64)"),
        ("", "accepted_at", "DATETIME"),
        ("", "used_at", "DATETIME"),
    ])

    for t in T.values():
        t["h"] = table_height(t["rows"])

    # 双总线：user_id / space_id
    user_bus, space_bus = 336, 362
    targets = ["chore", "account", "tx", "coupon", "notice"]
    user_drops = [anchor(T[k], "top", 0.5)[0] - 40 for k in targets]
    space_drops = [anchor(T[k], "top", 0.5)[0] + 40 for k in targets]

    riser_u = anchor(T["user"], "bottom", 0.5)[0]
    riser_s = anchor(T["space"], "bottom", 0.5)[0]
    cv.line([(riser_u, T["user"]["y"] + T["user"]["h"]), (riser_u, user_bus)], color=HALO, sw=4.6)
    cv.line([(riser_u, T["user"]["y"] + T["user"]["h"]), (riser_u, user_bus)], color=LINE, sw=1.5)
    cv.line([(user_drops[0], user_bus), (1752, user_bus)], color=HALO, sw=4.6)
    cv.line([(user_drops[0], user_bus), (1752, user_bus)], color=LINE, sw=1.5)

    cv.line([(riser_s, T["space"]["y"] + T["space"]["h"]), (riser_s, space_bus)], color=HALO, sw=4.6)
    cv.line([(riser_s, T["space"]["y"] + T["space"]["h"]), (riser_s, space_bus)], color=LINE, sw=1.5)
    cv.line([(space_drops[0], space_bus), (space_drops[-1], space_bus)], color=HALO, sw=4.6)
    cv.line([(space_drops[0], space_bus), (space_drops[-1], space_bus)], color=LINE, sw=1.5)

    label_bg(cv, (user_drops[0] + user_drops[1]) / 2, user_bus - 13, "user_id → app_user（1 : N）", 9.8)
    label_bg(cv, (space_drops[3] + space_drops[4]) / 2, space_bus + 13,
             "space_id → couple_space（1 : N）", 9.8)

    for k, ux, sx in zip(targets, user_drops, space_drops):
        fk_edge(cv, [(ux, user_bus), (ux, T[k]["y"])])
        fk_edge(cv, [(sx, space_bus), (sx, T[k]["y"])])

    # 订阅授权：从最右侧外边下到卡片顶部
    fk_edge(cv, [(1752, user_bus), (1752, 700), (1230, 700), (1230, T["sub"]["y"])])
    # 卡券类型 → 用户卡券：进入卡券底边
    fk_edge(cv, [anchor(T["ctype"], "top", 0.5), (890, 665), (1100, 665),
                 (1100, T["coupon"]["y"] + T["coupon"]["h"])])

    for t in T.values():
        draw_table(cv, t)

    er_legend(cv, 740, 100, 640, 190, [
        "表头颜色：绿=身份/空间　紫=积分/卡券/通知",
        "积分以 MySQL 账本为事实源，Redis bitmap 只记连续天数",
    ])

    # 无外键关联说明
    nx, ny, nw, nh = 1420, 720, 300, 250
    cv.rect(nx, ny, nw, nh, fill="#FFFDF7", stroke=BORDER, sw=1.2, r=10)
    cv.text(nx + 18, ny + 24, "应用层关联（无外键）", size=12.5, bold=True, color=GREEN_DARK)
    notes = [
        ("point_transaction.biz_id", False),
        ("↔ daily_chore.id / user_coupon.id", True),
        ("point_transaction.group_no", False),
        ("↔ user_coupon.settlement_group_no", True),
        ("point_rule / point_streak_bonus", False),
        ("↔ daily_chore.action_type", True),
        ("以上由 Service 保证，不建 DB 外键，", False),
        ("避免账本写入被业务表锁依赖。", False),
    ]
    for i, (s, indent) in enumerate(notes):
        cv.text(nx + 18 + (14 if indent else 0), ny + 54 + i * 22, s,
                size=10, color=MUTED if indent else "#55503F")

    cv.text(60, 982,
            "说明：point_account 以 user_id 为主键（一人一账户）；point_transaction 只追加不修改，"
            "UNIQUE(user_id,biz_type,biz_id,entry_type) 保证幂等；user_coupon 用 request_no 保证兑换幂等。",
            size=10, color=MUTED)
    cv.text(60, 1006,
            "状态：daily_chore PENDING_CONFIRMATION / CONFIRMED / REJECTED / EXPIRED / CANCELLED"
            " · user_coupon UNUSED → PENDING_ACCEPT → PENDING_COMPLETION → COMPLETED / FAILED"
            " · notification PENDING / SENT / READ",
            size=10, color=MUTED)
    return cv


# ---------------------------------------------------------------- 软件架构图
def band(cv: Canvas, x, y, w, h, title, subtitle, color):
    cv.rect(x, y, w, h, fill="#FFFDF8", stroke="#DDD4C1", sw=1.1, r=9)
    cv.rect(x, y, 4, h, fill=color, r=2)
    cv.text(x + 16, y + 20, title, size=10.8, bold=True, color=GREEN_DARK)
    if subtitle:
        cv.text(x + w - 14, y + 20, subtitle, size=8.6, color=MUTED, anchor="rm")


def schip(cv: Canvas, x, y, w, h, name, sub, color=GREEN):
    cv.rect(x, y, w, h, fill="#FFFFFF", stroke="#E3DAC6", sw=1, r=6)
    cv.rect(x, y, 2.5, h, fill=color, r=1.2)
    size = 9.2
    while size > 7.2 and text_w(name, size, True) > w - 16:
        size -= 0.2
    cv.text(x + 9, y + 13, name, size=size, bold=True, color="#2F3A33")
    cv.text(x + 9, y + 27, sub, size=7.8, color=MUTED)


def build_software_architecture():
    cv = Canvas(1800, 1060)
    cv.text(60, 46, "「今晚吃什么」软件架构图", size=26, bold=True, color=GREEN_DARK)
    cv.text(60, 80,
            "分层、包依赖与横切能力；与系统架构图（部署/基础设施视角）互补",
            size=12, color=MUTED)

    # ---------------- 前端
    fx, fy, fw, fh = 60, 110, 380, 480
    cv.rect(fx, fy, fw, fh, fill="#FFFDF7", stroke="#D8CFBB", sw=1.2, r=10)
    cv.rect(fx, fy, fw, 44, fill="#F3EDE0", r=10)
    cv.rect(fx, fy + 22, fw, 22, fill="#F3EDE0")
    cv.text(fx + 16, fy + 17, "前端 · 微信小程序", size=12, bold=True, color=GREEN_DARK)
    cv.text(fx + 16, fy + 33, "uni-app 3 · Vue 3.4 · Vite 5 · TDesign UniApp 1.0",
            size=8.2, color=MUTED)

    cv.text(fx + 16, 172, "页面层  pages/（11 个）", size=9.6, bold=True, color="#5B5546")
    pages = ["今天", "选菜", "冰箱", "我们", "菜谱详情", "添加菜品",
             "分类管理", "今晚菜单", "采购清单", "最近晚餐", "爱的小金库"]
    for i, p in enumerate(pages):
        col, row = i % 3, i // 3
        x = 76 + col * 110
        y = 186 + row * 32
        cv.rect(x, y, 104, 26, fill="#FFFFFF", stroke="#E3DAC6", sw=1, r=6)
        cv.text(x + 52, y + 13, p, size=9, color="#3B372E", anchor="mm")

    cv.text(fx + 16, 326, "组件层  components/", size=9.6, bold=True, color="#5B5546")
    comps = [("dish-card", "菜品卡片"), ("dish-cover", "封面占位"),
             ("empty-state", "空状态"), ("daily-actions", "今日劳动")]
    for i, (name, sub) in enumerate(comps):
        col, row = i % 2, i // 2
        x = 76 + col * 166
        y = 340 + row * 32
        cv.rect(x, y, 160, 26, fill="#FFFFFF", stroke="#E3DAC6", sw=1, r=6)
        cv.text(x + 8, y + 13, name, size=8.6, bold=True, color="#3B372E", mono=True)
        cv.text(x + 92, y + 13, sub, size=8, color=MUTED)

    cv.text(fx + 16, 416, "工具层  utils / store", size=9.6, bold=True, color="#5B5546")
    utils = [
        "request.js：baseURL · JWT · 401 重登 · 超时",
        "store/user.js：reactive 单例（不引 Pinia）",
        "auth · token · selection · format · feedback",
        "subscribe · upload · constants",
    ]
    for i, line in enumerate(utils):
        cv.text(fx + 16, 434 + i * 19, line, size=8.8, color="#4A463C")

    cv.text(fx + 16, 522, "运行时", size=9.6, bold=True, color="#5B5546")
    cv.text(fx + 16, 540, "编译目标 mp-weixin · 原生 tabBar · TDesign easycom", size=8.8, color="#4A463C")
    cv.text(fx + 16, 558, "生产主包 ≈ 0.62MB，无需分包", size=8.8, color="#4A463C")

    # 前后端契约
    cx, cy, cw, ch = 60, 610, 380, 350
    cv.rect(cx, cy, cw, ch, fill="#FFFDF7", stroke=BORDER, sw=1.2, r=10)
    cv.text(cx + 16, cy + 24, "前后端契约与错误处理", size=11.5, bold=True, color=GREEN_DARK)
    contracts = [
        "统一响应 ApiResponse{code,message,data,requestId}",
        "请求头 Authorization: Bearer <JWT>",
        "40101 → 清 token，uni.login 后重试一次",
        "40904 → 版本冲突，刷新计划详情",
        "40905 → 当日计划已存在，打开该计划",
        "40401 → 不存在或无权访问；42901 → 稍后再试",
        "上传 wx.uploadFile（multipart，≤5MB）",
        "图片地址 /uploads/... + ASSET_BASE_URL",
        "页面 onShow 重新拉取，不依赖前端缓存",
        "请求超时 10s，失败统一 toast 提示",
    ]
    for i, line in enumerate(contracts):
        ly = cy + 52 + i * 30
        cv.circle(cx + 20, ly, 2.1, fill=GOLD)
        cv.text(cx + 31, ly, line, size=8.9, color="#4A463C")

    # ---------------- 后端
    bx, by, bw, bh = 600, 110, 1140, 890
    cv.rect(bx, by, bw, bh, fill="#FFFDF6", stroke="#CFC6AF", sw=1.4, r=12)
    cv.rect(bx, by, bw, 44, fill="#EDF1E8", r=12)
    cv.rect(bx, by + 22, bw, 22, fill="#EDF1E8")
    cv.text(bx + 18, by + 17, "后端 · Spring Boot 3.3.5 单体（Java 17）", size=12.5, bold=True, color=GREEN_DARK)
    cv.text(bx + 18, by + 34,
            "com.dinnerplan.{auth, user, space, ingredient, recipe, mealplan, shopping, fridge, upload, health, wallet, common, config}",
            size=8, color=MUTED)

    # 接口层
    band(cv, 616, 164, 908, 138, "接口层 · Controller（11 个已验收 + wallet 4 个脚手架）",
         "DTO 入参 / VO 出参 · @Valid 校验 · 统一包装", DOMAIN["identity"])
    controllers = [
        ("AuthController", "/v1/auth"), ("UserController", "/v1/users"),
        ("SpaceController", "/v1/spaces"), ("IngredientController", "/v1/ingredients"),
        ("RecipeController", "/v1/recipes"), ("RecipeCategoryController", "/v1/recipe-categories"),
        ("MealPlanController", "/v1/meal-plans"), ("ShoppingController", "/v1/shopping-lists"),
        ("FridgeController", "/v1/fridge"), ("UploadController", "/v1/uploads"),
        ("HealthController", "/v1/health"), ("Wallet ×4", "/v1/points 等（未验收）"),
    ]
    for i, (name, path) in enumerate(controllers):
        col, row = i % 6, i // 6
        schip(cv, 632 + col * 146, 196 + row * 44, 140, 36, name, path, DOMAIN["identity"])

    # 应用层
    band(cv, 616, 328, 908, 138, "应用层 · Service", "用例编排 · @Transactional · 空间权限 · 跨功能调用", DOMAIN["plan"])
    services = [
        ("AuthService", "登录 / 签发 token"), ("SpaceService", "创建 / 加入 / 上限"),
        ("IngredientService", "食材 CRUD"), ("RecipeService", "菜谱 / 配方 / 步骤"),
        ("RecipeCategoryService", "分类管理"), ("MealPlanService", "状态机 / 乐观锁"),
        ("ShoppingListService", "生成 / 勾选 / stale"), ("FridgeService", "库存 / 临期"),
        ("CoverStorageService", "图片重编码"), ("WalletStubService", "脚手架（未验收）"),
    ]
    for i, (name, sub) in enumerate(services):
        col, row = i % 5, i // 5
        schip(cv, 632 + col * 176, 360 + row * 44, 170, 36, name, sub, DOMAIN["plan"])

    # 领域层（缩进，留出左侧旁路通道）
    band(cv, 720, 492, 804, 110, "领域层 · Domain", "纯计算 · 不依赖 Spring 与数据库", "#5C7A52")
    domains = [
        ("QuantityAggregator", "合并 · 缩放 · 取整"),
        ("InviteCodeGenerator", "6 位邀请码"),
        ("UnitType", "单位与取整规则"),
        ("状态判断", "计划 / 清单流转"),
    ]
    for i, (name, sub) in enumerate(domains):
        schip(cv, 736 + i * 194, 524, 186, 36, name, sub, "#5C7A52")

    # 数据访问层
    band(cv, 616, 628, 908, 110, "数据访问层 · Mapper", "MyBatis-Plus BaseMapper + XML", "#546E7A")
    mappers = [
        ("BaseMapper", "单表 Wrapper / 分页"),
        ("RecipeMapper.xml", "联表查询"),
        ("MealPlanMapper.xml", "计划详情"),
        ("ShoppingMapper.xml", "清单聚合"),
    ]
    for i, (name, sub) in enumerate(mappers):
        schip(cv, 632 + i * 222, 660, 212, 36, name, sub, "#546E7A")
    cv.text(632, 716,
            "注：简单单表查询由 Service 直接使用 Wrapper；复杂联表走 XML，不把 SQL 写进 Controller。",
            size=8.4, color=MUTED)

    # 数据模型
    band(cv, 616, 764, 908, 90, "数据模型 · Model", "22 张表对应实体，统一放 model 包", "#8A7B5C")
    cv.text(632, 802, "AppUser · CoupleSpace · CoupleSpaceMember · Ingredient · FridgeItem · Recipe",
            size=8.8, color="#4A463C", mono=False)
    cv.text(632, 822, "RecipeCategory · RecipeIngredient · RecipeStep · MealPlan · MealPlanItem · ShoppingList …",
            size=8.8, color="#4A463C")

    # 基础设施
    band(cv, 616, 880, 1100, 110, "基础设施 · Infrastructure", "外部服务与存储", "#3E7C6A")
    infra = [
        ("MySQL 8（RDS）", "22 表 · InnoDB · 唯一键"),
        ("Redis 7（可选）", "缓存 / 限流 / bitmap"),
        ("本地磁盘 uploads", "JPEG · /uploads 静态"),
        ("微信开放接口", "code2Session / 订阅消息"),
    ]
    for i, (name, sub) in enumerate(infra):
        schip(cv, 632 + i * 266, 912, 250, 44, name, sub, "#3E7C6A")

    # 横切能力
    rx, ry, rw, rh = 1564, 164, 152, 690
    cv.rect(rx, ry, rw, rh, fill="#F7F3E8", stroke="#E3DAC6", sw=1.1, r=9)
    cv.text(rx + 14, ry + 20, "横切能力", size=10.4, bold=True, color=GREEN_DARK)
    cv.text(rx + 14, ry + 36, "common / config", size=8, color=MUTED)
    aspects = [
        ("统一响应", "ApiResponse"),
        ("错误处理", "ErrorCode"),
        ("鉴权", "AuthInterceptor"),
        ("请求号", "RequestIdFilter"),
        ("缓存", "CacheService"),
        ("限流", "RateLimiter"),
        ("序列化", "JacksonConfig"),
        ("上传配置", "UploadProperties"),
        ("启动校验", "AppConfigValidator"),
    ]
    for i, (cn, en) in enumerate(aspects):
        ay = ry + 60 + i * 70
        cv.circle(rx + 16, ay, 2.2, fill=GOLD)
        cv.text(rx + 25, ay, cn, size=9.2, bold=True, color="#3B372E")
        cv.text(rx + 25, ay + 14, en, size=7.6, color=MUTED, mono=True)

    # ---------------- 连线
    arrow(cv, [(444, 230), (600, 230)], label=None)
    label_bg(cv, 520, 210, "HTTPS · JSON", 8.6)
    label_bg(cv, 520, 250, "Bearer JWT", 8.6)

    arrow(cv, [(700, 302), (700, 328)])
    cv.text(710, 315, "调用 · 参数校验", size=8.2, color=MUTED)

    arrow(cv, [(760, 466), (760, 492)])
    cv.text(770, 479, "复杂计算下沉", size=8.2, color=MUTED)

    # Service → Mapper 旁路
    arrow(cv, [(624, 466), (624, 628)], color="#8A7F6A", sw=1.4)
    cv.text(632, 612, "单表 Wrapper / 联表 XML", size=8.2, color=MUTED)

    arrow(cv, [(700, 738), (700, 764)])
    cv.text(710, 751, "MyBatis-Plus 映射", size=8.2, color=MUTED)

    arrow(cv, [(700, 854), (700, 880)])
    cv.text(710, 867, "JDBC / 网络", size=8.2, color=MUTED)

    # 横切 → 各层（虚线）
    for cy_band in (233, 397, 547, 683, 809):
        cv.line([(1524, cy_band), (1560, cy_band)], color="#C9BFA6", sw=1.2, dash=(4, 3))

    # 页脚
    cv.text(60, 1018,
            "依赖规则：Controller → Service → Domain / Mapper；Controller 不得直连 Mapper；跨功能调用对方 Service；"
            "实体（model）不得直接作为 API 响应；common 不放业务逻辑。",
            size=8.8, color="#5B5546")
    cv.text(60, 1040,
            "实线箭头 = 调用 / 依赖；虚线 = 横切能力被各层复用；wallet 为脚手架，未纳入本轮 35 个验收接口。",
            size=8.8, color=MUTED)
    return cv


# ---------------------------------------------------------------- 业务流程图
def flow_node(cv: Canvas, x, y, w, h, title, sub=None, color=GREEN, r=9, dashed=None):
    cv.rect(x, y, w, h, fill="#FFFFFF", stroke=color, sw=1.6, r=r, dash=dashed)
    if sub:
        cv.text(x + w / 2, y + h / 2 - 7, title, size=11, bold=True, color=GREEN_DARK, anchor="mm")
        cv.text(x + w / 2, y + h / 2 + 10, sub, size=8.3, color=MUTED, anchor="mm")
    else:
        cv.text(x + w / 2, y + h / 2, title, size=11, bold=True, color=GREEN_DARK, anchor="mm")


def diamond(cv: Canvas, cx, cy, w, h, text, color=GOLD):
    pts = [(cx, cy - h / 2), (cx + w / 2, cy), (cx, cy + h / 2), (cx - w / 2, cy)]
    cv.poly(pts, fill="#FFFCF1", stroke=color, sw=1.6)
    cv.text(cx, cy, text, size=10, bold=True, color="#4A3A1E", anchor="mm")


def build_business_flow():
    cv = Canvas(1500, 1420)
    cv.text(60, 46, "「今晚吃什么」业务流程图", size=26, bold=True, color=GREEN_DARK)
    cv.text(60, 80, "选菜 → 定菜单 → 确认 → 采购 → 完成 → 归档；菱形为判断，虚线为可选/回退路径", size=11.5, color=MUTED)

    # 阶段底色
    for y, h, label in ((110, 340, "阶段一 · 准备"), (470, 380, "阶段二 · 计划"), (870, 480, "阶段三 · 采购与完成")):
        cv.rect(60, y, 1380, h, fill="#FBF7EC", stroke=None, r=12)
        cv.text(82, y + 22, label, size=10.5, bold=True, color="#8A7F66")

    # 阶段一
    flow_node(cv, 360, 140, 280, 54, "微信登录", "uni.login → POST /auth/login", r=27)
    diamond(cv, 500, 278, 270, 112, "已有空间？")
    flow_node(cv, 360, 368, 280, 54, "创建空间 / 邀请码加入", "初始化 21 种默认食材")

    arrow(cv, [(500, 194), (500, 222)])
    arrow(cv, [(500, 334), (500, 368)])
    cv.text(512, 351, "否", size=9, color=GOLD)
    arrow(cv, [(635, 278), (720, 278), (720, 430), (500, 430)])
    cv.text(650, 264, "是", size=9, color=GOLD)
    arrow(cv, [(500, 422), (500, 470)])

    # 菜谱与食材维护（可选）
    cv.rect(1130, 150, 300, 130, fill="#FFFFFF", stroke="#B9AE95", sw=1.4, r=9, dash=(5, 4))
    cv.text(1146, 172, "菜谱与食材维护", size=10.5, bold=True, color=GREEN_DARK)
    cv.text(1146, 188, "首次使用 / 新增菜品时（可选）", size=8, color=MUTED)
    for i, line in enumerate(["食材：名称 / 分类 / 单位 / 常备",
                              "分类：空间级，名称 1–8 字",
                              "菜谱：封面 / 配方 / 有序步骤"]):
        cv.text(1146, 210 + i * 19, line, size=8.4, color="#4A463C")
    arrow(cv, [(1270, 280), (1270, 440), (700, 440), (700, 498), (640, 498)], dash=(5, 4), color="#8A7F66")
    cv.text(1000, 430, "维护后去选菜", size=8.2, color=MUTED)

    # 阶段二
    flow_node(cv, 360, 470, 280, 56, "选菜", "分类 / 搜索 / 随机推荐")
    arrow(cv, [(500, 526), (500, 560)])
    flow_node(cv, 360, 560, 280, 56, "今晚菜单", "人数 1–4 · 菜品 1–12 · 备注")
    arrow(cv, [(500, 616), (500, 644)])
    diamond(cv, 500, 700, 270, 112, "确认菜单？")

    flow_node(cv, 760, 674, 250, 52, "保存草稿", "DRAFT，可继续编辑")
    arrow(cv, [(635, 700), (760, 700)])
    cv.text(700, 686, "否", size=9, color=GOLD)
    arrow(cv, [(885, 674), (885, 600), (640, 600)], dash=(5, 4), color="#8A7F66")
    cv.text(742, 588, "继续编辑", size=8.2, color=MUTED)

    arrow(cv, [(500, 756), (500, 790)])
    cv.text(512, 773, "是", size=9, color=GOLD)
    flow_node(cv, 360, 790, 280, 56, "确认菜单", "DRAFT → CONFIRMED")

    # 撤回支线
    cv.rect(80, 780, 240, 56, fill="#FFF8F6", stroke="#B0806A", sw=1.5, r=9, dash=(5, 4))
    cv.text(200, 800, "撤回为草稿", size=10.5, bold=True, color="#7A4A38", anchor="mm")
    cv.text(200, 818, "删除已有采购清单", size=8.3, color="#8A6A58", anchor="mm")
    arrow(cv, [(360, 818), (320, 818)], color="#B0806A")
    arrow(cv, [(200, 780), (200, 600), (360, 600)], dash=(5, 4), color="#B0806A")
    cv.text(210, 588, "改菜重来", size=8.2, color="#8A6A58")

    # 冰箱（并行）
    cv.rect(1130, 560, 300, 160, fill="#FFFFFF", stroke="#B9AE95", sw=1.4, r=9, dash=(5, 4))
    cv.text(1146, 582, "冰箱（并行）", size=10.5, bold=True, color=GREEN_DARK)
    for i, line in enumerate(["存入 / 调整 / 取出（可新增食材）",
                              "临期提醒（expiry_date）",
                              "按现有食材推荐菜谱"]):
        cv.text(1146, 606 + i * 20, line, size=8.4, color="#4A463C")
    arrow(cv, [(1130, 592), (1080, 592), (1080, 515), (640, 515)], dash=(5, 4), color="#8A7F66")
    cv.text(880, 503, "按现有食材推荐", size=8.2, color=MUTED)

    # 阶段三
    arrow(cv, [(500, 846), (500, 874)])
    diamond(cv, 500, 930, 280, 112, "同时生成清单？")

    flow_node(cv, 760, 904, 290, 56, "生成采购清单", "合并 / 缩放 / 取整 · 幂等")
    arrow(cv, [(640, 930), (760, 930)])
    cv.text(700, 916, "是", size=9, color=GOLD)

    cv.rect(80, 920, 250, 80, fill="#FBFAF6", stroke="#B9AE95", sw=1.3, r=9, dash=(4, 3))
    cv.text(96, 942, "暂不生成", size=10, bold=True, color="#5B5546")
    cv.text(96, 962, "计划页可稍后手动生成", size=8.2, color=MUTED)
    cv.text(96, 980, "（首次确认则不产生清单）", size=8.2, color=MUTED)
    arrow(cv, [(360, 930), (330, 930)], color="#8A7F66")
    cv.text(344, 916, "否", size=9, color=GOLD)

    arrow(cv, [(905, 960), (905, 1000)])
    flow_node(cv, 760, 1000, 290, 56, "采购勾选", "PENDING → PURCHASED / SKIPPED")
    arrow(cv, [(905, 1056), (905, 1090)])
    flow_node(cv, 760, 1090, 290, 56, "完成晚餐", "CONFIRMED → COMPLETED · 清单 DONE")
    arrow(cv, [(905, 1146), (905, 1180)])
    flow_node(cv, 760, 1180, 290, 54, "归档到最近晚餐", "历史列表可回看", r=27)

    # 关键规则备注
    cv.rect(80, 1050, 330, 200, fill="#FFFDF7", stroke=BORDER, sw=1.1, r=10)
    cv.text(98, 1074, "关键计算与规则", size=10.5, bold=True, color=GREEN_DARK)
    for i, line in enumerate([
        "数量 = 配方数量 × 用餐人数 ÷ 基准人数",
        "计数单位向上取整；克/毫升 HALF_UP 2 位",
        "常备食材默认跳过（PANTRY），可恢复",
        "一份计划一份清单，重复生成为更新",
        "撤回后重新确认：旧清单已删除，重新生成",
    ]):
        cv.circle(100, 1100 + i * 26, 2.1, fill=GOLD)
        cv.text(110, 1100 + i * 26, line, size=8.5, color="#4A463C")

    # 图例
    cv.line([(60, 1372), (110, 1372)], color=LINE, sw=1.8)
    cv.poly([(110, 1372), (102, 1368), (102, 1376)], fill=LINE)
    cv.text(120, 1372, "主流程", size=9, color="#5B5546")

    cv.line([(190, 1372), (240, 1372)], color="#8A7F66", sw=1.8, dash=(5, 4))
    cv.poly([(240, 1372), (232, 1368), (232, 1376)], fill="#8A7F66")
    cv.text(250, 1372, "可选 / 回退", size=9, color="#5B5546")

    diamond(cv, 330, 1372, 44, 24, "", color=GOLD)
    cv.text(362, 1372, "判断", size=9, color="#5B5546")

    cv.text(60, 1398,
            "状态说明：计划 DRAFT → CONFIRMED → COMPLETED；撤回会删除采购清单，重新确认时可再次生成（旧清单的已购状态不保留）。",
            size=8.8, color=MUTED)
    return cv


# ---------------------------------------------------------------- 入口
def main():
    OUT.mkdir(parents=True, exist_ok=True)
    jobs = [
        ("architecture", build_architecture()),
        ("software-architecture", build_software_architecture()),
        ("business-flow", build_business_flow()),
        ("er-core", build_er_core()),
        ("er-wallet", build_er_wallet()),
    ]
    for name, cv in jobs:
        png = OUT / f"{name}.png"
        svg = OUT / f"{name}.svg"
        cv.render_png(png, scale=2)
        cv.render_svg(svg)
        print(f"written: {png.relative_to(ROOT)}  ({cv.w}x{cv.h} @2x)")
        print(f"written: {svg.relative_to(ROOT)}")

    # 同步到交付文档目录，保证交付包自包含
    delivery = ROOT / "docs" / "delivery"
    copies = [
        ("architecture.png", delivery / "03-系统设计" / "系统架构图.png"),
        ("software-architecture.png", delivery / "03-系统设计" / "软件架构图.png"),
        ("business-flow.png", delivery / "01-产品设计" / "业务流程图.png"),
        ("er-core.png", delivery / "04-数据库设计" / "ER关系图.png"),
        ("er-wallet.png", delivery / "04-数据库设计" / "ER关系图-激励域.png"),
    ]
    for src, dst in copies:
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(OUT / src, dst)
        print(f"copied:  {dst.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
