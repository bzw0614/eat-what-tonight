#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成交付物「功能清单.xlsx」。

输出：docs/delivery/01-产品设计/功能清单.xlsx
依赖：openpyxl（仓库自带 Python 运行时已提供）
数据来源：按当前实现整理，与 README / docs/04-api.md / db/schema.sql 对齐。
"""

from __future__ import annotations

import math
from pathlib import Path

from openpyxl import Workbook
from openpyxl.styles import Alignment, Border, Font, PatternFill, Side
from openpyxl.utils import get_column_letter

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "docs" / "delivery" / "01-产品设计" / "功能清单.xlsx"

# 编号自动生成；元组：模块、功能、说明、接口/页面、优先级、状态、验收方式
ROWS = [
    ("认证", "微信登录", "code 换 openid，首次自动建用户，签发 7 天 JWT；不返回 openid/session_key", "POST /auth/login", "高", "已验收", "smoke"),
    ("认证", "JWT 鉴权", "拦截 /v1/**，验签写入 UserContext，失败返回 40101", "AuthInterceptor", "高", "已验收", "smoke"),
    ("认证", "401 自动重登", "前端捕获 40101 后清 token、uni.login 并重试一次", "utils/request.js", "中", "已验收", "手测"),
    ("认证", "mock 登录（仅本地）", "local/test 支持 mock:xxx；生产启动校验拒绝 mock", "WxApiClient", "中", "已验收", "单测 + 启动校验"),
    ("认证", "退出登录", "前端清除本地 token；服务端无状态，不提供退出接口", "utils/token.js", "低", "已验收", "手测"),

    ("空间", "创建空间", "创建者角色、6 位邀请码、初始化 21 种默认食材", "POST /spaces", "高", "已验收", "smoke"),
    ("空间", "邀请码加入", "6 位、大小写不敏感；已满 40901、无效 40402", "POST /spaces/join", "高", "已验收", "smoke"),
    ("空间", "当前空间与成员", "返回空间、邀请码、成员列表与角色", "GET /spaces/current", "高", "已验收", "smoke"),
    ("空间", "成员上限与并发", "条件更新 + 唯一键保证最多 2 人，并发只成功 1 人", "SpaceService + DB", "高", "已验收", "smoke S3"),
    ("空间", "退出空间", "普通退出保留空间；创建者退出转移角色；最后一人退出删除空间与全部数据", "POST /spaces/leave", "中", "已验收", "集成测试"),
    ("空间", "移除成员", "仅创建者可移除；被移除者立即失去权限，邀请码自动轮换", "DELETE /spaces/members/{userId}", "中", "已验收", "集成测试"),
    ("空间", "空间数据隔离", "查询全部带 space_id，跨空间统一 40401", "Service 层", "高", "已验收", "smoke S2"),

    ("食材", "食材列表", "空间食材，按分类、排序返回", "GET /ingredients", "高", "已验收", "smoke"),
    ("食材", "新增食材", "空间内名称唯一，分类与单位必填", "POST /ingredients", "高", "已验收", "smoke"),
    ("食材", "编辑食材", "可改名称/分类/常备；被引用后单位不可改", "PUT /ingredients/{id}", "中", "已验收", "smoke"),
    ("食材", "删除食材", "被配方、清单或冰箱引用时返回 40903", "DELETE /ingredients/{id}", "中", "已验收", "smoke"),
    ("食材", "默认 21 种食材", "创建空间时自动生成", "IngredientDefaults", "高", "已验收", "smoke"),

    ("菜谱分类", "分类列表", "空间级分类，按 sort 排序", "GET /recipe-categories", "高", "已验收", "smoke"),
    ("菜谱分类", "新增分类", "名称 1–8 字，空间内唯一", "POST /recipe-categories", "高", "已验收", "smoke"),
    ("菜谱分类", "删除分类", "分类下有菜品或为最后一个时不可删", "DELETE /recipe-categories/{id}", "中", "已验收", "smoke"),
    ("菜谱分类", "分类空间隔离", "(space_id, category_id) 复合外键约束", "DB 约束", "高", "已验收", "smoke"),

    ("菜谱", "菜谱列表", "分类 / 关键字 / 分页，仅返回 ENABLED", "GET /recipes", "高", "已验收", "smoke"),
    ("菜谱", "菜谱详情", "配方、有序步骤、封面、基础信息", "GET /recipes/{id}", "高", "已验收", "smoke"),
    ("菜谱", "新增菜谱", "名称 ≤64、配方 1–20 项、步骤 ≤20、烹饪 1–240 分钟", "POST /recipes", "高", "已验收", "smoke"),
    ("菜谱", "编辑菜谱", "整体替换；不传 steps 时保留原步骤", "PUT /recipes/{id}", "高", "已验收", "smoke"),
    ("菜谱", "停用 / 启用", "停用后不进入列表与推荐，历史数据仍可看", "PATCH /recipes/{id}/status", "中", "已验收", "smoke"),
    ("菜谱", "删除菜谱", "被计划引用时返回 40903，只能停用", "DELETE /recipes/{id}", "中", "已验收", "smoke"),
    ("菜谱", "有序烹饪步骤", "最多 20 步，按 step_no 展示", "POST / PUT /recipes", "中", "已验收", "smoke"),
    ("菜谱", "随机推荐", "1–5 道（默认 3），排除近 7 天已完成菜谱", "GET /recipes/recommend", "中", "已验收", "smoke"),

    ("菜品封面", "上传封面", "拍照/相册，JPEG/PNG，≤5MB", "POST /uploads/recipe-cover", "中", "已验收", "smoke"),
    ("菜品封面", "图片重编码", "最长边 1600，统一转 JPEG 去元数据", "CoverStorageService", "中", "已验收", "代码走查 + 手测"),
    ("菜品封面", "旧图清理", "替换或删除时事务提交后删除旧文件", "CoverStorageService", "低", "已验收", "代码走查"),

    ("晚餐计划", "创建草稿", "日期唯一、人数 1–4、菜品 1–12、备注 ≤200", "POST /meal-plans", "高", "已验收", "smoke"),
    ("晚餐计划", "修改草稿", "version 乐观锁，冲突返回 40904", "PUT /meal-plans/{id}", "高", "已验收", "smoke"),
    ("晚餐计划", "计划详情", "菜品、状态、关联清单引用", "GET /meal-plans/{id}", "高", "已验收", "smoke"),
    ("晚餐计划", "列表与历史", "日期范围、状态、分页；历史按日期倒序", "GET /meal-plans", "高", "已验收", "smoke"),
    ("晚餐计划", "确认菜单", "DRAFT → CONFIRMED，可带 generateShoppingList", "POST /meal-plans/{id}/confirm", "高", "已验收", "smoke"),
    ("晚餐计划", "撤回为草稿", "CONFIRMED → DRAFT，同时删除采购清单", "POST /meal-plans/{id}/reopen", "高", "已验收", "smoke"),
    ("晚餐计划", "完成晚餐", "COMPLETED，清单置 DONE，进入历史", "POST /meal-plans/{id}/complete", "高", "已验收", "smoke"),
    ("晚餐计划", "删除计划", "DRAFT/CONFIRMED 可删并级联清单；COMPLETED 不可删", "DELETE /meal-plans/{id}", "中", "已验收", "smoke"),

    ("采购清单", "生成清单", "仅 CONFIRMED；合并、缩放、取整，幂等", "POST /meal-plans/{id}/shopping-list", "高", "已验收", "smoke"),
    ("采购清单", "清单详情", "汇总 + stale/editable 标记", "GET /shopping-lists/{id}", "高", "已验收", "smoke"),
    ("采购清单", "勾选已购", "PURCHASED 记录时间，可取消回 PENDING", "PATCH /shopping-lists/{id}/items/{itemId}", "高", "已验收", "smoke"),
    ("采购清单", "标记已有/常备", "SKIPPED + OWNED / PANTRY，常备可恢复待购", "PATCH /shopping-lists/{id}/items/{itemId}", "高", "已验收", "smoke"),
    ("采购清单", "采购备注", "单项备注 ≤100 字", "PATCH /shopping-lists/{id}/items/{itemId}", "低", "已验收", "smoke"),
    ("采购清单", "自动 DONE / ACTIVE", "待购为 0 自动完成，改回待购恢复", "ShoppingListService", "中", "已验收", "smoke"),
    ("采购清单", "并发生成", "计划行锁 + 唯一键，无重复清单与重复项", "smoke S3", "高", "已验收", "smoke"),

    ("冰箱", "冰箱概览", "冷藏/冷冻分区、临期统计、可用菜谱推荐", "GET /fridge", "高", "已验收", "smoke"),
    ("冰箱", "存入食材", "可输入新食材（不存在则创建），默认冷藏", "POST /fridge/items", "高", "已验收", "smoke"),
    ("冰箱", "调整库存", "数量/保质期/分类/存放区，一种食材一行", "PUT /fridge/items/{id}", "中", "已验收", "smoke"),
    ("冰箱", "取出食材", "删除该行库存", "DELETE /fridge/items/{id}", "中", "已验收", "smoke"),
    ("冰箱", "临期判定", "≤3 天 EXPIRING，已过期 EXPIRED，无日期 UNKNOWN", "FridgeService", "中", "已验收", "smoke"),
    ("冰箱", "按现有食材推荐", "匹配冰箱食材与菜谱配方", "GET /fridge", "中", "已验收", "smoke"),

    ("系统", "健康检查", "status / db / time，公开访问", "GET /api/v1/health", "中", "已验收", "手测"),
    ("系统", "统一响应与错误码", "ApiResponse + 13 个业务错误码 + 全局异常", "common/api、common/error", "高", "已验收", "smoke"),
    ("系统", "请求号", "读取或生成 X-Request-Id，写入 MDC 与响应头", "RequestIdFilter", "低", "已验收", "代码走查"),
    ("系统", "启动配置校验", "prod 禁止 mock、校验 JWT ≥32 字节与微信参数", "AppConfigValidator", "高", "已验收", "单测"),

    ("前端", "11 个页面与 4 个 tab", "今天 / 选菜 / 冰箱 / 我们 + 7 个二级页", "pages.json", "高", "已验收", "构建 + 手测"),
    ("前端", "统一请求封装", "baseURL、JWT、10s 超时、401 重登、错误 toast", "utils/request.js", "高", "已验收", "手测"),
    ("前端", "空/加载/错误态", "各页面统一处理，小屏不遮挡", "pages/*", "中", "已验收", "手测"),
    ("前端", "生产构建", "mp-weixin 构建通过，主包 ≈0.62MB", "npm run build:mp-weixin", "高", "已验收", "构建"),

    ("积分卡券（脚手架）", "劳动记录", "COOK/WASH 待确认、确认、拒绝、过期", "/v1/daily-actions", "低", "脚手架未验收", "未覆盖"),
    ("积分卡券（脚手架）", "积分账户与流水", "账本只追加，唯一键保证幂等", "/v1/points", "低", "脚手架未验收", "未覆盖"),
    ("积分卡券（脚手架）", "商城 / 兑换 / 使用", "卡券类型、兑换、接受、完成结算", "/v1/coupons", "低", "脚手架未验收", "未覆盖"),
    ("积分卡券（脚手架）", "站内通知", "PENDING → SENT → READ，定时补发", "/v1/notifications", "低", "脚手架未验收", "未覆盖"),
    ("积分卡券（脚手架）", "微信订阅消息", "授权后下发，失败保留站内通知", "WeChatSubscribeService", "低", "脚手架未验收", "未覆盖"),
]

HEADERS = ["编号", "模块", "功能", "功能说明", "接口 / 页面", "优先级", "状态", "验收方式"]

INK = "294634"
ZEBRA = "FBF9F3"
BORDER = Side(style="thin", color="D9D1BF")
FONT = "微软雅黑"


def style_header(ws, row, cols):
    for c in range(1, cols + 1):
        cell = ws.cell(row=row, column=c)
        cell.fill = PatternFill("solid", fgColor=INK)
        cell.font = Font(name=FONT, size=10.5, bold=True, color="FFFFFF")
        cell.alignment = Alignment(horizontal="center", vertical="center")
        cell.border = Border(left=BORDER, right=BORDER, top=BORDER, bottom=BORDER)


def build():
    wb = Workbook()
    ws = wb.active
    ws.title = "功能清单"

    widths = [8, 16, 24, 58, 38, 8, 16, 18]
    for i, w in enumerate(widths, start=1):
        ws.column_dimensions[get_column_letter(i)].width = w

    ws.merge_cells(start_row=1, start_column=1, end_row=1, end_column=len(HEADERS))
    title = ws.cell(row=1, column=1, value="「今晚吃什么」功能清单 v1.0 · 2026-11-22")
    title.font = Font(name=FONT, size=14, bold=True, color=INK)
    title.alignment = Alignment(horizontal="left", vertical="center")
    ws.row_dimensions[1].height = 30

    for i, h in enumerate(HEADERS, start=1):
        ws.cell(row=2, column=i, value=h)
    style_header(ws, 2, len(HEADERS))
    ws.row_dimensions[2].height = 24

    for idx, (module, name, desc, api, prio, status, verify) in enumerate(ROWS, start=1):
        r = idx + 2
        values = [f"F-{idx:02d}", module, name, desc, api, prio, status, verify]
        for c, v in enumerate(values, start=1):
            cell = ws.cell(row=r, column=c, value=v)
            cell.font = Font(name=FONT, size=9.5, color="33312C")
            cell.border = Border(left=BORDER, right=BORDER, top=BORDER, bottom=BORDER)
            cell.alignment = Alignment(
                horizontal="center" if c in (1, 6) else "left",
                vertical="top",
                wrap_text=c in (3, 4, 5, 8),
            )
            if idx % 2 == 0:
                cell.fill = PatternFill("solid", fgColor=ZEBRA)
        status_cell = ws.cell(row=r, column=7)
        status_cell.fill = PatternFill(
            "solid", fgColor="E8F1E6" if status == "已验收" else "FBF0DA")
        status_cell.font = Font(name=FONT, size=9.5, bold=True,
                                color="2E5A3A" if status == "已验收" else "8A5A16")
        lines = 1
        for c, v in enumerate(values, start=1):
            if c in (3, 4, 5, 8) and v:
                usable = max(widths[c - 1] - 2, 8)
                display = sum(2 if ord(ch) > 127 else 1 for ch in str(v))
                lines = max(lines, math.ceil(display / usable))
        ws.row_dimensions[r].height = max(28, 14 * lines + 8)

    last = len(ROWS) + 2
    ws.auto_filter.ref = f"A2:H{last}"
    ws.freeze_panes = "A3"

    # ---------------- 统计
    st = wb.create_sheet("统计")
    st.column_dimensions["A"].width = 20
    st.column_dimensions["B"].width = 12
    st.column_dimensions["C"].width = 12
    st.column_dimensions["D"].width = 14
    st.merge_cells("A1:D1")
    t = st.cell(row=1, column=1, value="功能统计")
    t.font = Font(name=FONT, size=13, bold=True, color=INK)
    st.row_dimensions[1].height = 28

    modules = []
    for row in ROWS:
        if row[0] not in modules:
            modules.append(row[0])

    st.cell(row=2, column=1, value="模块")
    st.cell(row=2, column=2, value="功能数")
    st.cell(row=2, column=3, value="已验收")
    st.cell(row=2, column=4, value="脚手架未验收")
    style_header(st, 2, 4)
    for i, m in enumerate(modules, start=3):
        rows = [r for r in ROWS if r[0] == m]
        st.cell(row=i, column=1, value=m).font = Font(name=FONT, size=10)
        st.cell(row=i, column=2, value=len(rows)).alignment = Alignment(horizontal="center")
        st.cell(row=i, column=3, value=sum(1 for r in rows if r[5] == "已验收")).alignment = Alignment(horizontal="center")
        st.cell(row=i, column=4, value=sum(1 for r in rows if r[5] != "已验收")).alignment = Alignment(horizontal="center")
        for c in range(1, 5):
            st.cell(row=i, column=c).border = Border(left=BORDER, right=BORDER, top=BORDER, bottom=BORDER)

    total_row = len(modules) + 3
    st.cell(row=total_row, column=1, value="合计").font = Font(name=FONT, size=10, bold=True)
    st.cell(row=total_row, column=2, value=len(ROWS)).font = Font(name=FONT, size=10, bold=True)
    st.cell(row=total_row, column=3,
            value=sum(1 for r in ROWS if r[5] == "已验收")).font = Font(name=FONT, size=10, bold=True)
    st.cell(row=total_row, column=4,
            value=sum(1 for r in ROWS if r[5] != "已验收")).font = Font(name=FONT, size=10, bold=True)
    for c in range(1, 5):
        st.cell(row=total_row, column=c).border = Border(left=BORDER, right=BORDER, top=BORDER, bottom=BORDER)
        st.cell(row=total_row, column=c).fill = PatternFill("solid", fgColor="F2EDDD")

    # 优先级与证据
    st.cell(row=total_row + 2, column=1, value="优先级分布").font = Font(name=FONT, size=10.5, bold=True, color=INK)
    for i, p in enumerate(["高", "中", "低"], start=total_row + 3):
        st.cell(row=i, column=1, value=p).font = Font(name=FONT, size=10)
        st.cell(row=i, column=2, value=sum(1 for r in ROWS if r[4] == p)).alignment = Alignment(horizontal="center")

    st.cell(row=total_row + 7, column=1, value="验收证据").font = Font(name=FONT, size=10.5, bold=True, color=INK)
    evidence = [
        ("接口", "37 个已验收接口，见 README 与 docs/04-api.md"),
        ("E2E", "scripts/smoke_test.py：260 项检查"),
        ("单测", "mvn clean test：22 个测试"),
        ("构建", "npm run build:mp-weixin：主包 ≈0.62MB"),
    ]
    for i, (k, v) in enumerate(evidence, start=total_row + 8):
        st.cell(row=i, column=1, value=k).font = Font(name=FONT, size=10)
        st.merge_cells(start_row=i, start_column=2, end_row=i, end_column=4)
        st.cell(row=i, column=2, value=v).font = Font(name=FONT, size=9.5, color="55503F")

    # ---------------- 说明
    info = wb.create_sheet("说明")
    info.column_dimensions["A"].width = 96
    notes = [
        ("功能清单说明", True),
        ("", False),
        ("1. 本表按当前实现整理，覆盖 37 个已验收接口与 11 个页面；wallet（积分/卡券/通知）为脚手架，单独标注未验收。", False),
        ("2. 状态定义：已验收 = 接口可用且有 smoke/单测/构建或手测证据；脚手架未验收 = 代码与表结构存在但未纳入 260 项检查。", False),
        ("3. 优先级：高 = 主流程必需；中 = 常用增强；低 = 辅助或体验项。", False),
        ("4. 验收方式：smoke = scripts/smoke_test.py；单测 = mvn clean test；构建 = npm run build:mp-weixin；手测 = 微信开发者工具。", False),
        ("5. 数据来源：README、docs/04-api.md、db/schema.sql、docs/delivery/01-产品设计/产品需求文档.md。", False),
        ("6. 重新生成：python scripts/gen_feature_list.py。", False),
        ("7. 增量（2026-11-22）：劳动确认/拒绝已实现并有集成测试（WalletChoreFlowTest）；共享页面新增 10 秒轮询同步（utils/sync.js）；新增退出空间/移除成员（SpaceMembershipFlowTest）。", False),
        ("", False),
        ("本期非目标（不在清单内）", True),
        ("微服务 / API 网关 / Kafka / Elasticsearch / Nacos / Seata / ShardingSphere", False),
        ("退出空间、多空间、冰箱批次表、食材图片、多图上传、图片裁剪", False),
        ("积分/卡券正式功能（当前仅脚手架，未验收）", False),
    ]
    for i, (text, bold) in enumerate(notes, start=1):
        cell = info.cell(row=i, column=1, value=text)
        cell.font = Font(name=FONT, size=10 if not bold else 11.5, bold=bold,
                         color=INK if bold else "4A463C")
        cell.alignment = Alignment(wrap_text=True, vertical="top")

    OUT.parent.mkdir(parents=True, exist_ok=True)
    wb.save(OUT)
    print(f"written: {OUT.relative_to(ROOT)}  ({len(ROWS)} rows)")


if __name__ == "__main__":
    build()
