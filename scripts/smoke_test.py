#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
「今晚吃什么」MVP 端到端冒烟测试（仅标准库）。

前置：后端已在 http://127.0.0.1:8080/api 启动，数据库已执行 schema.sql + seed.sql，
      本地 profile 允许 mock 登录。
运行：python scripts/smoke_test.py
退出码：0 全部通过；1 存在失败。
"""
import json
import os
import sys
import threading
import time
import urllib.error
import urllib.request
import base64
import uuid
from urllib.parse import quote
from datetime import date, timedelta

BASE = os.environ.get("SMOKE_BASE_URL", "http://127.0.0.1:8080/api/v1")
RUN = str(int(time.time()))[-6:]
TODAY = date.today()
TOMORROW = TODAY + timedelta(days=1)

passed = 0
failed = []
opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))


def request(method, path, body=None, token=None, timeout=20):
    data = None
    if body is not None:
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json; charset=utf-8")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with opener.open(req, timeout=timeout) as resp:
            return resp.status, json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        raw = exc.read().decode("utf-8", errors="replace")
        try:
            return exc.code, json.loads(raw)
        except Exception:
            return exc.code, {"raw": raw}


def check(name, condition, detail=""):
    global passed
    if condition:
        passed += 1
        print("PASS  " + name)
    else:
        failed.append(name + (": " + str(detail) if detail else ""))
        print("FAIL  " + name + ("  -> " + str(detail) if detail else ""))


def expect(name, method, path, status, body=None, token=None, code=0):
    actual_status, payload = request(method, path, body, token)
    ok = actual_status == status and payload.get("code") == code
    check(name, ok, "HTTP %s code=%s payload=%s" % (actual_status, payload.get("code"), payload))
    return payload.get("data")


def login(suffix, nickname):
    data = expect("登录 " + suffix, "POST", "/auth/login", 200,
                  {"code": "mock:" + suffix, "nickname": nickname})
    return data["token"], data


def upload_file(path, token, content, filename="cover.png", content_type="image/png"):
    boundary = "----eatwhat" + uuid.uuid4().hex
    body = (
        f"--{boundary}\r\n"
        f'Content-Disposition: form-data; name="file"; filename="{filename}"\r\n'
        f"Content-Type: {content_type}\r\n\r\n"
    ).encode("utf-8") + content + f"\r\n--{boundary}--\r\n".encode("utf-8")
    req = urllib.request.Request(BASE + path, data=body, method="POST")
    req.add_header("Content-Type", "multipart/form-data; boundary=" + boundary)
    req.add_header("Authorization", "Bearer " + token)
    try:
        with opener.open(req, timeout=20) as resp:
            return resp.status, json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        raw = exc.read().decode("utf-8", errors="replace")
        try:
            return exc.code, json.loads(raw)
        except Exception:
            return exc.code, {"raw": raw}


def main():
    # ---------- 0. 健康检查 ----------
    health = expect("健康检查 db=UP", "GET", "/health", 200)
    check("健康检查 data.db=UP", health.get("db") == "UP", health)

    # ---------- 1. 登录 / 空间 ----------
    token_a, login_a = login("a" + RUN, "小林")
    token_b, _ = login("b" + RUN, "小周")
    token_c, _ = login("c" + RUN, "第三人")
    token_d, _ = login("d" + RUN, "无空间")
    check("新用户首次登录 spaceId=null", login_a["spaceId"] is None, login_a)
    relogin_status, relogin_payload = request(
        "POST", "/auth/login", {"code": "mock:a" + RUN}, None)
    check("已有用户无昵称重复登录", relogin_status == 200
          and relogin_payload.get("code") == 0, relogin_payload)
    expect("无 token 访问 /users/me 返回 40101", "GET", "/users/me", 401, code=40101)

    space = expect("A 创建空间", "POST", "/spaces", 200,
                   {"name": "我们的小家"}, token_a)
    invite = space["inviteCode"]
    check("邀请码为 6 位大写", len(invite) == 6 and invite == invite.upper(), invite)
    check("创建后成员数 1", space["memberCount"] == 1, space["memberCount"])
    check("创建者角色 CREATOR", space["myRole"] == "CREATOR", space["myRole"])
    space_id = space["id"]

    joined = expect("B 邀请码加入（小写）", "POST", "/spaces/join", 200,
                    {"inviteCode": invite.lower()}, token_b)
    check("B 加入后 spaceId 一致", joined["id"] == space_id, joined["id"])
    check("B 角色 MEMBER", joined["myRole"] == "MEMBER", joined["myRole"])
    current = expect("A 查看空间", "GET", "/spaces/current", 200, token=token_a)
    check("空间成员数 2", current["memberCount"] == 2, current["memberCount"])
    check("成员列表 2 人", len(current["members"]) == 2, current["members"])

    expect("C 加入已满空间返回 40901", "POST", "/spaces/join", 409,
           {"inviteCode": invite}, token_c, code=40901)
    expect("B 重复创建空间返回 40902", "POST", "/spaces", 409,
           {"name": "另一个空间"}, token_b, code=40902)
    expect("无效邀请码返回 40402", "POST", "/spaces/join", 404,
           {"inviteCode": "ZZZZZZ"}, token_c, code=40402)
    expect("无空间用户访问计划列表返回 40403", "GET", "/meal-plans", 404,
           token=token_d, code=40403)
    expect("无空间用户查看空间返回 40403", "GET", "/spaces/current", 404,
           token=token_d, code=40403)

    me = expect("B 查看 /users/me", "GET", "/users/me", 200, token=token_b)
    check("B 的 /users/me spaceId 正确", me["spaceId"] == space_id, me)

    # ---------- 2. 食材 / 菜谱 ----------
    ingredients = expect("食材字典", "GET", "/ingredients", 200, token=token_a)
    check("食材数量 >= 20", len(ingredients) >= 20, len(ingredients))

    ingredient_id = {item["name"]: item["id"] for item in ingredients}

    new_ingredient = expect("新增食材", "POST", "/ingredients", 200, {
        "name": "测试食材",
        "category": "OTHER",
        "unit": "个",
        "pantry": False
    }, token_a)
    custom_ingredient_id = new_ingredient["id"]
    check("新增食材字段正确", new_ingredient["name"] == "测试食材"
          and new_ingredient["unit"] == "个", new_ingredient)
    updated_ingredient = expect("编辑食材", "PUT",
                                "/ingredients/%d" % custom_ingredient_id, 200, {
                                    "name": "测试食材改",
                                    "category": "SEASONING",
                                    "unit": "克",
                                    "pantry": True
                                }, token_a)
    check("编辑食材字段正确", updated_ingredient["name"] == "测试食材改"
          and updated_ingredient["pantry"] is True, updated_ingredient)
    expect("食材重名返回 40001", "POST", "/ingredients", 400, {
        "name": "番茄",
        "category": "OTHER",
        "unit": "个",
        "pantry": False
    }, token_a, code=40001)
    expect("删除未使用食材", "DELETE",
           "/ingredients/%d" % custom_ingredient_id, 200, token=token_a)
    ingredients_after = expect("删除后食材字典", "GET", "/ingredients", 200, token=token_a)
    check("删除后食材字典不含测试食材",
          not any(item["id"] == custom_ingredient_id for item in ingredients_after),
          ingredients_after)

    category_list = expect("分类列表", "GET", "/recipe-categories", 200, token=token_a)
    check("默认分类 7 个", len(category_list) == 7, category_list)
    baking = expect("新增分类 烘焙", "POST", "/recipe-categories", 200,
                    {"name": "烘焙"}, token_a)
    check("新增分类名称正确", baking["name"] == "烘焙", baking)
    expect("重复分类名返回 40001", "POST", "/recipe-categories", 400,
           {"name": "烘焙"}, token_a, code=40001)

    # 没有预置菜谱：先由测试空间自己创建 4 道菜，覆盖后续计划/清单场景
    recipe_specs = [
        ("番茄炒蛋", "家常菜", 15, 2, [("番茄", 300), ("鸡蛋", 3), ("食用油", 15), ("盐", 3), ("白糖", 5)]),
        ("番茄牛腩", "家常菜", 90, 2, [("牛腩", 500), ("番茄", 400), ("姜", 10), ("盐", 3), ("生抽", 15), ("食用油", 10)]),
        ("蒜蓉西兰花", "素菜", 10, 2, [("西兰花", 400), ("蒜", 15), ("盐", 2), ("食用油", 10)]),
        ("可乐鸡翅", "荤菜", 30, 2, [("鸡翅", 8), ("可乐", 330), ("生抽", 15), ("姜", 5), ("食用油", 10), ("盐", 2)]),
    ]
    recipe_ids = {}
    for name, category, minutes, base_servings, ingredient_rows in recipe_specs:
        created = expect("创建菜谱 " + name, "POST", "/recipes", 200, {
            "name": name,
            "category": category,
            "cookMinutes": minutes,
            "baseServings": base_servings,
            "description": "自动化测试菜谱",
            "imageUrl": None,
            "ingredients": [
                {"ingredientId": ingredient_id[ingredient_name], "quantity": quantity}
                for ingredient_name, quantity in ingredient_rows
            ],
            "steps": (
                [{"content": "番茄切块，鸡蛋打散"},
                 {"content": "热锅下油，先炒鸡蛋再下番茄"}]
                if name == "番茄炒蛋" else []
            )
        }, token_a)
        recipe_ids[name] = created["id"]
    r_tomato_egg = recipe_ids["番茄炒蛋"]
    r_tomato_beef = recipe_ids["番茄牛腩"]
    r_broccoli = recipe_ids["蒜蓉西兰花"]
    r_cola = recipe_ids["可乐鸡翅"]

    # 再补 4 道备用菜，保证“推荐排除最近已完成”有足够候选，不会触发补足逻辑
    for index in range(1, 5):
        expect("创建备用菜 %d" % index, "POST", "/recipes", 200, {
            "name": "备用菜%d" % index,
            "category": "其他",
            "cookMinutes": 10,
            "baseServings": 2,
            "description": None,
            "imageUrl": None,
            "ingredients": [{"ingredientId": ingredient_id["番茄"], "quantity": 50}]
        }, token_a)

    recipe_page = expect("菜谱列表", "GET", "/recipes?page=1&size=10", 200, token=token_a)
    check("菜谱总数 8", recipe_page["total"] == 8, recipe_page["total"])
    card = recipe_page["records"][0]
    check("菜谱卡片 ingredientCount=5", card["ingredientCount"] == 5, card)
    home_page = expect("菜谱按分类筛选 家常菜", "GET", "/recipes?category=%E5%AE%B6%E5%B8%B8%E8%8F%9C", 200, token=token_a)
    check("家常菜分类 2 道", home_page["total"] == 2, home_page["total"])
    keyword_page = expect("菜谱关键字搜索 番茄", "GET", "/recipes?keyword=%E7%95%AA%E8%8C%84",
                          200, token=token_a)
    check("关键字 番茄 命中 >= 2", keyword_page["total"] >= 2, keyword_page["total"])
    detail = expect("菜谱详情", "GET", "/recipes/%d" % r_tomato_egg, 200, token=token_a)
    check("菜谱详情配方 5 条", len(detail["ingredients"]) == 5, detail["ingredients"])
    check("菜谱详情步骤 2 步且有序", [(s["stepNo"], s["content"]) for s in detail["steps"]]
          == [(1, "番茄切块，鸡蛋打散"), (2, "热锅下油，先炒鸡蛋再下番茄")], detail["steps"])
    check("配方数量为基准人数下数量", detail["ingredients"][0]["quantity"] == 300.0,
          detail["ingredients"][0])
    recommend = expect("随机推荐 3 道", "GET", "/recipes/recommend?count=3", 200, token=token_a)
    check("推荐 3 道且不重复", len(recommend) == 3 and len({r["id"] for r in recommend}) == 3,
          recommend)

    # ---------- 3. 创建计划 / 校验 ----------
    plan_date = TODAY.isoformat()
    plan = expect("创建晚餐计划", "POST", "/meal-plans", 200,
                  {"planDate": plan_date, "servings": 2, "remark": "少放辣",
                   "items": [{"recipeId": r_tomato_egg}, {"recipeId": r_tomato_beef}]}, token_a)
    plan_id = plan["id"]
    check("新建为 DRAFT/version=0", plan["status"] == "DRAFT" and plan["version"] == 0, plan)
    check("计划总烹饪时间 105", plan["totalCookMinutes"] == 105, plan["totalCookMinutes"])
    check("未生成清单 shoppingList=null", plan["shoppingList"] is None, plan["shoppingList"])

    expect("同日期重复创建返回 40905 且带 planId", "POST", "/meal-plans", 409,
           {"planDate": plan_date, "servings": 2, "items": [{"recipeId": r_tomato_egg}]},
           token_a, code=40905)
    expect("非法人数 5 返回 40001", "POST", "/meal-plans", 400,
           {"planDate": TOMORROW.isoformat(), "servings": 5, "items": [{"recipeId": r_tomato_egg}]},
           token_a, code=40001)
    expect("重复菜品返回 40001", "POST", "/meal-plans", 400,
           {"planDate": TOMORROW.isoformat(), "servings": 2,
            "items": [{"recipeId": r_tomato_egg}, {"recipeId": r_tomato_egg}]}, token_a, code=40001)
    expect("不可见菜谱返回 40401", "POST", "/meal-plans", 404,
           {"planDate": TOMORROW.isoformat(), "servings": 2,
            "items": [{"recipeId": 9999}]}, token_a, code=40401)
    expect("草稿直接生成清单返回 40903", "POST",
           "/meal-plans/%d/shopping-list" % plan_id, 409, token=token_a, code=40903)

    # ---------- 4. 确认 + 生成清单（固定用例） ----------
    confirmed = expect("确认菜单", "POST", "/meal-plans/%d/confirm" % plan_id, 200,
                       {"version": 0, "generateShoppingList": False}, token_a)
    check("确认后 CONFIRMED/version=1", confirmed["status"] == "CONFIRMED"
          and confirmed["version"] == 1, confirmed)
    check("关闭生成时不生成采购清单", confirmed["shoppingList"] is None,
          confirmed["shoppingList"])
    expect("确认后修改返回 40903", "PUT", "/meal-plans/%d" % plan_id, 409,
           {"servings": 3, "items": [{"recipeId": r_tomato_egg}], "version": 1},
           token_a, code=40903)

    deletable_date = (TODAY + timedelta(days=9)).isoformat()
    deletable_plan = expect("创建待删除菜单", "POST", "/meal-plans", 200,
                            {"planDate": deletable_date, "servings": 2,
                             "items": [{"recipeId": r_tomato_egg}]}, token_a)
    expect("确认待删除菜单", "POST",
           "/meal-plans/%d/confirm" % deletable_plan["id"], 200,
           {"version": 0, "generateShoppingList": False}, token_a)
    expect("删除已确认菜单", "DELETE",
           "/meal-plans/%d?version=1" % deletable_plan["id"], 200, token=token_a)
    expect("删除后已确认菜单不可见", "GET",
           "/meal-plans/%d" % deletable_plan["id"], 404, token=token_a, code=40401)

    shop = expect("生成采购清单", "POST", "/meal-plans/%d/shopping-list" % plan_id,
                  200, token=token_b)
    list_id = shop["id"]
    items = {item["name"]: item for item in shop["items"]}
    check("清单 8 项", len(shop["items"]) == 8, len(shop["items"]))
    check("番茄 700 克", items.get("番茄", {}).get("requiredQty") == 700.0
          and items["番茄"]["unit"] == "克", items.get("番茄"))
    check("鸡蛋 3 个", items.get("鸡蛋", {}).get("requiredQty") == 3.0
          and items["鸡蛋"]["unit"] == "个", items.get("鸡蛋"))
    check("牛腩 500 克", items.get("牛腩", {}).get("requiredQty") == 500.0, items.get("牛腩"))
    check("姜 10 克", items.get("姜", {}).get("requiredQty") == 10.0, items.get("姜"))
    check("食用油 25 毫升", items.get("食用油", {}).get("requiredQty") == 25.0, items.get("食用油"))
    check("盐 6 克", items.get("盐", {}).get("requiredQty") == 6.0, items.get("盐"))
    summary = shop["summary"]
    check("汇总 pending=4 purchased=0 skipped=4",
          (summary["pendingCount"], summary["purchasedCount"], summary["skippedCount"])
          == (4, 0, 4), summary)
    check("常备跳过 4 项", summary["pantrySkippedCount"] == 4, summary)

    # 幂等：连续生成 3 次
    list_ids = {list_id}
    for _ in range(3):
        again = expect("重复生成清单", "POST", "/meal-plans/%d/shopping-list" % plan_id,
                       200, token=token_a)
        list_ids.add(again["id"])
    check("重复生成仍为同一清单", len(list_ids) == 1, list_ids)
    detail_plan = expect("计划详情带清单引用", "GET", "/meal-plans/%d" % plan_id, 200, token=token_a)
    ref = detail_plan["shoppingList"]
    check("清单引用 totalCount=8 pendingCount=4",
          (ref["totalCount"], ref["pendingCount"]) == (8, 4), ref)
    check("清单引用 stale=false", ref["stale"] is False, ref)

    # ---------- 5. 勾选 / 已有 ----------
    tomato_id = items["番茄"]["id"]
    ginger_id = items["姜"]["id"]
    update = expect("标记番茄已购", "PATCH",
                    "/shopping-lists/%d/items/%d" % (list_id, tomato_id), 200,
                    {"status": "PURCHASED"}, token_b)
    check("番茄 PURCHASED 且有 purchasedAt", update["item"]["status"] == "PURCHASED"
          and update["item"]["purchasedAt"], update["item"])
    check("标记已购后 pending=3", update["summary"]["pendingCount"] == 3, update["summary"])
    update = expect("标记姜已有", "PATCH",
                    "/shopping-lists/%d/items/%d" % (list_id, ginger_id), 200,
                    {"status": "SKIPPED", "skipReason": "OWNED"}, token_b)
    check("姜 SKIPPED/OWNED", update["item"]["status"] == "SKIPPED"
          and update["item"]["skipReason"] == "OWNED", update["item"])
    check("汇总 pending=2 owned=1", (update["summary"]["pendingCount"],
                                     update["summary"]["ownedSkippedCount"]) == (2, 1),
          update["summary"])
    shop_b = expect("B 查看清单看到最新状态", "GET", "/shopping-lists/%d" % list_id,
                    200, token=token_b)
    tomato_state = {item["name"]: item for item in shop_b["items"]}["番茄"]
    check("两人状态共享", tomato_state["status"] == "PURCHASED", tomato_state)
    expect("SKIPPED 缺少 skipReason 返回 40001", "PATCH",
           "/shopping-lists/%d/items/%d" % (list_id, ginger_id), 400,
           {"status": "SKIPPED"}, token_a, code=40001)

    # ---------- 6. 撤回 / 改菜 / 重新确认自动删除并重建清单 ----------
    reopened = expect("撤回为草稿", "POST", "/meal-plans/%d/reopen" % plan_id, 200,
                      {"version": 1}, token_a)
    check("撤回后 DRAFT/version=2", reopened["status"] == "DRAFT"
          and reopened["version"] == 2, reopened)
    check("撤回后采购清单已删除", reopened["shoppingList"] is None,
          reopened["shoppingList"])
    expect("撤回后旧清单访问返回 40401", "GET",
           "/shopping-lists/%d" % list_id, 404, token=token_a, code=40401)
    updated = expect("改菜加蒜蓉西兰花", "PUT", "/meal-plans/%d" % plan_id, 200,
                     {"servings": 2, "remark": "加一个菜",
                      "items": [{"recipeId": r_tomato_egg}, {"recipeId": r_tomato_beef}, {"recipeId": r_broccoli}],
                      "version": 2}, token_a)
    check("修改后 version=3", updated["version"] == 3, updated["version"])
    expect("旧 version 修改返回 40904", "PUT", "/meal-plans/%d" % plan_id, 409,
           {"servings": 2, "items": [{"recipeId": r_tomato_egg}], "version": 2},
           token_a, code=40904)
    reconfirmed = expect("重新确认", "POST", "/meal-plans/%d/confirm" % plan_id, 200,
                         {"version": 3, "generateShoppingList": True}, token_a)
    check("重新确认 version=4", reconfirmed["version"] == 4, reconfirmed["version"])
    rebuilt_ref = reconfirmed["shoppingList"]
    check("重新确认后自动重建清单", rebuilt_ref is not None
          and rebuilt_ref["id"] != list_id, rebuilt_ref)
    check("自动重建后 stale=false", rebuilt_ref["stale"] is False, rebuilt_ref)
    old_list_id = list_id
    list_id = rebuilt_ref["id"]
    expect("旧清单已删除", "GET", "/shopping-lists/%d" % old_list_id, 404,
           token=token_a, code=40401)
    shop2 = expect("查看自动重建清单", "GET", "/shopping-lists/%d" % list_id,
                   200, token=token_a)
    items2 = {item["name"]: item for item in shop2["items"]}
    check("重建后清单 10 项", len(shop2["items"]) == 10, len(shop2["items"]))
    check("重建后 stale=false", shop2["stale"] is False, shop2["stale"])
    check("重建后番茄状态重置为待购", items2.get("番茄", {}).get("status") == "PENDING",
          items2.get("番茄"))
    check("重建后姜状态重置为待购", items2.get("姜", {}).get("status") == "PENDING",
          items2.get("姜"))
    check("新增西兰花待购", items2.get("西兰花", {}).get("status") == "PENDING",
          items2.get("西兰花"))
    check("新增蒜待购", items2.get("蒜", {}).get("status") == "PENDING", items2.get("蒜"))
    check("盐数量合并为 8 克", items2.get("盐", {}).get("requiredQty") == 8.0, items2.get("盐"))
    check("重建后 pending=6 且无已购", (shop2["summary"]["pendingCount"],
                                      shop2["summary"]["purchasedCount"]) == (6, 0),
          shop2["summary"])
    tomato_id = items2["番茄"]["id"]
    ginger_id = items2["姜"]["id"]

    # 3 人取整场景：先撤回，再改人数
    # ---------- 7. 完成 / 历史 / 只读 ----------
    # 当前计划为 CONFIRMED version=4；改 3 人需先撤回
    reopened2 = expect("再次撤回（为 3 人场景）", "POST", "/meal-plans/%d/reopen" % plan_id,
                       200, {"version": 4}, token_a)
    expect("3 人计划重新生成（草稿）返回 40903", "POST",
           "/meal-plans/%d/shopping-list" % plan_id, 409, token=token_a, code=40903)
    updated3 = expect("改为 3 人并保留菜品", "PUT", "/meal-plans/%d" % plan_id, 200,
                      {"servings": 3, "items": [{"recipeId": r_tomato_egg}, {"recipeId": r_tomato_beef},
                                                {"recipeId": r_broccoli}], "version": 5}, token_a)
    confirmed3 = expect("3 人计划重新确认", "POST", "/meal-plans/%d/confirm" % plan_id, 200,
                        {"version": 6, "generateShoppingList": True}, token_a)
    rebuilt3_ref = confirmed3["shoppingList"]
    check("3 人确认后自动重建清单", rebuilt3_ref is not None
          and rebuilt3_ref["id"] != list_id, rebuilt3_ref)
    list_id = rebuilt3_ref["id"]
    shop3 = expect("查看 3 人自动重建清单", "GET", "/shopping-lists/%d" % list_id,
                   200, token=token_a)
    items3 = {item["name"]: item for item in shop3["items"]}
    check("3 人番茄 1050 克", items3.get("番茄", {}).get("requiredQty") == 1050.0,
          items3.get("番茄"))
    check("3 人鸡蛋 5 个（向上取整）", items3.get("鸡蛋", {}).get("requiredQty") == 5.0,
          items3.get("鸡蛋"))
    check("3 人重建后状态重置", items3.get("番茄", {}).get("status") == "PENDING"
          and items3.get("姜", {}).get("status") == "PENDING", items3.get("番茄"))
    tomato_id = items3["番茄"]["id"]
    ginger_id = items3["姜"]["id"]

    completed = expect("完成晚餐", "POST", "/meal-plans/%d/complete" % plan_id, 200,
                       {"version": 7}, token_a)
    check("完成后 COMPLETED", completed["status"] == "COMPLETED", completed)
    shop_done = expect("完成后清单 DONE", "GET", "/shopping-lists/%d" % list_id, 200, token=token_b)
    check("清单归档 DONE 且不可编辑", shop_done["status"] == "DONE"
          and shop_done["editable"] is False, shop_done)
    expect("完成后清单编辑返回 40903", "PATCH",
           "/shopping-lists/%d/items/%d" % (list_id, tomato_id), 409,
           {"status": "PENDING"}, token_a, code=40903)
    expect("完成后计划不可撤回", "POST", "/meal-plans/%d/reopen" % plan_id, 409,
           {"version": 8}, token_a, code=40903)

    history = expect("历史晚餐列表", "GET", "/meal-plans?status=COMPLETED", 200, token=token_a)
    check("历史包含 1 条且状态 COMPLETED", history["total"] == 1
          and history["records"][0]["status"] == "COMPLETED", history)
    check("历史 recipeNames 最多 3 个", len(history["records"][0]["recipeNames"]) == 3,
          history["records"][0])

    recommend2 = expect("推荐排除最近已完成菜品", "GET", "/recipes/recommend?count=3",
                        200, token=token_a)
    check("推荐不含已完成计划的菜", not ({r_tomato_egg, r_tomato_beef, r_broccoli} & {r["id"] for r in recommend2}),
          recommend2)

    # ---------- 8. 并发 ----------
    plan2 = expect("并发用计划（明天）", "POST", "/meal-plans", 200,
                   {"planDate": TOMORROW.isoformat(), "servings": 2,
                    "items": [{"recipeId": r_tomato_egg}, {"recipeId": r_tomato_beef}]}, token_a)
    plan2_id = plan2["id"]
    expect("并发计划确认", "POST", "/meal-plans/%d/confirm" % plan2_id, 200,
           {"version": 0}, token_a)
    results = []
    lock = threading.Lock()

    def generate():
        status, payload = request("POST", "/meal-plans/%d/shopping-list" % plan2_id,
                                  token=token_a)
        with lock:
            results.append((status, payload))

    threads = [threading.Thread(target=generate) for _ in range(8)]
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()
    ok = [p for s, p in results if s == 200 and p.get("code") == 0]
    check("并发生成 8 次均成功", len(ok) == 8, results)
    check("并发生成只有 1 份清单", len({p["data"]["id"] for p in ok}) == 1,
          [p["data"]["id"] for p in ok])
    check("并发生成无重复项", len(ok[0]["data"]["items"]) == 8, ok[0]["data"]["items"])

    # 并发抢最后一个名额
    token_h, _ = login("h" + RUN, "H")
    token_i, _ = login("i" + RUN, "I")
    token_j, _ = login("j" + RUN, "J")
    space_h = expect("H 创建空间", "POST", "/spaces", 200, {"name": "并发测试"}, token_h)
    join_results = []

    def join(token):
        status, payload = request("POST", "/spaces/join",
                                  {"inviteCode": space_h["inviteCode"]}, token)
        with lock:
            join_results.append((status, payload.get("code")))

    threads = [threading.Thread(target=join, args=(t,)) for t in (token_i, token_j)]
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()
    codes = sorted(code for _, code in join_results)
    check("并发抢位仅 1 人成功", codes == [0, 40901], join_results)

    # ---------- 9. 删除草稿 / 跨空间隔离 ----------
    draft_date = (TODAY + timedelta(days=3)).isoformat()
    draft = expect("创建待删除草稿", "POST", "/meal-plans", 200,
                   {"planDate": draft_date, "servings": 2, "items": [{"recipeId": r_tomato_egg}]},
                   token_a)
    expect("删除草稿", "DELETE", "/meal-plans/%d?version=0" % draft["id"], 200, token=token_a)
    expect("删除后查看返回 40401", "GET", "/meal-plans/%d" % draft["id"], 404,
           token=token_a, code=40401)

    token_e, _ = login("e" + RUN, "E")
    token_f, _ = login("f" + RUN, "F")
    space_e = expect("E 创建第二个空间", "POST", "/spaces", 200, {"name": "另一个家"}, token_e)
    expect("F 加入第二个空间", "POST", "/spaces/join", 200,
           {"inviteCode": space_e["inviteCode"]}, token_f)
    expect("跨空间删除分类返回 40401", "DELETE",
           "/recipe-categories/%d" % baking["id"], 404, token=token_e, code=40401)
    e_ingredients = expect("E 查看自己的食材", "GET", "/ingredients", 200, token=token_e)
    e_ingredient_id = {item["name"]: item["id"] for item in e_ingredients}
    check("E 空间独立初始化 21 种食材", len(e_ingredients) == 21, len(e_ingredients))
    e_recipe = expect("E 创建自己的菜谱", "POST", "/recipes", 200, {
        "name": "E 的家常菜",
        "category": "家常菜",
        "cookMinutes": 10,
        "baseServings": 2,
        "description": None,
        "imageUrl": None,
        "ingredients": [{"ingredientId": e_ingredient_id["番茄"], "quantity": 200}]
    }, token_e)
    plan_e = expect("E 创建计划", "POST", "/meal-plans", 200,
                    {"planDate": (TODAY + timedelta(days=4)).isoformat(), "servings": 2,
                     "items": [{"recipeId": e_recipe["id"]}]}, token_e)
    expect("E 确认计划", "POST", "/meal-plans/%d/confirm" % plan_e["id"], 200,
           {"version": 0}, token_e)
    expect("跨空间读取计划返回 40401", "GET", "/meal-plans/%d" % plan_e["id"], 404,
           token=token_a, code=40401)
    shop_e = expect("E 生成清单", "POST", "/meal-plans/%d/shopping-list" % plan_e["id"],
                    200, token=token_e)
    expect("跨空间读取清单返回 40401", "GET", "/shopping-lists/%d" % shop_e["id"], 404,
           token=token_a, code=40401)
    expect("跨空间修改清单项返回 40401", "PATCH",
           "/shopping-lists/%d/items/%d" % (shop_e["id"], shop_e["items"][0]["id"]), 404,
           {"status": "PURCHASED"}, token_a, code=40401)

    # ---------- 10. 自建菜谱 ----------
    tiny_png = base64.b64decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk"
        "+A8AAQUBAScY42YAAAAASUVORK5CYII="
    )
    upload_status, upload_payload = upload_file(
        "/uploads/recipe-cover", token_a, tiny_png)
    cover_url = (upload_payload.get("data") or {}).get("url")
    check("上传菜谱封面", upload_status == 200 and upload_payload.get("code") == 0
          and isinstance(cover_url, str)
          and cover_url.startswith("/uploads/recipes/%d/" % space_id), upload_payload)

    custom_name = "自建菜谱" + RUN
    custom_body = {
        "name": custom_name,
        "category": "主食",
        "cookMinutes": 20,
        "baseServings": 2,
        "description": "自动化测试自建菜谱",
        "imageUrl": cover_url,
        "ingredients": [
            {"ingredientId": ingredient_id["番茄"], "quantity": 200},
            {"ingredientId": ingredient_id["西兰花"], "quantity": 300}
        ],
        "steps": [
            {"content": "番茄切块"},
            {"content": "西兰花焯水"},
            {"content": "一起翻炒调味"}
        ]
    }
    custom = expect("新增菜谱", "POST", "/recipes", 200, custom_body, token_a)
    custom_id = custom["id"]
    check("新增菜谱 status=ENABLED", custom["status"] == "ENABLED", custom)
    check("新增菜谱配方 2 项", len(custom["ingredients"]) == 2, custom["ingredients"])

    normal_custom = expect("菜谱列表包含新菜品", "GET",
                           "/recipes?keyword=%s&page=1&size=50" % quote(custom_name), 200,
                           token=token_a)
    check("菜谱列表包含新菜品",
          any(item["id"] == custom_id for item in normal_custom["records"]), normal_custom)
    detail_custom = expect("菜谱详情", "GET", "/recipes/%d" % custom_id, 200,
                           token=token_a)
    check("菜谱详情配方正确", detail_custom["name"] == custom_name
          and len(detail_custom["ingredients"]) == 2, detail_custom)
    check("新增菜谱步骤 3 步", [s["content"] for s in detail_custom["steps"]]
          == ["番茄切块", "西兰花焯水", "一起翻炒调味"], detail_custom["steps"])

    edit_body = dict(custom_body)
    edit_body["name"] = custom_name + "改"
    edit_body["ingredients"] = [{"ingredientId": ingredient_id["番茄"], "quantity": 250}]
    edit_body["steps"] = [{"content": "番茄切块"}, {"content": "翻炒出锅"}]
    edited = expect("编辑菜谱", "PUT", "/recipes/%d" % custom_id, 200,
                    edit_body, token_a)
    check("编辑后名称与配方更新", edited["name"] == custom_name + "改"
          and edited["ingredients"][0]["quantity"] == 250.0, edited)
    check("编辑后步骤替换为 2 步", [s["content"] for s in edited["steps"]]
          == ["番茄切块", "翻炒出锅"], edited["steps"])

    edit_without_steps = dict(edit_body)
    edit_without_steps.pop("steps")
    edit_without_steps["name"] = custom_name + "再改"
    preserved = expect("编辑菜谱不传 steps", "PUT", "/recipes/%d" % custom_id, 200,
                       edit_without_steps, token_a)
    check("不传 steps 时保留原步骤", [s["content"] for s in preserved["steps"]]
          == ["番茄切块", "翻炒出锅"], preserved["steps"])

    disabled = expect("停用菜谱", "PATCH", "/recipes/%d/status" % custom_id, 200,
                      {"status": "DISABLED"}, token_a)
    check("停用后 status=DISABLED", disabled["status"] == "DISABLED", disabled)
    normal_after_disable = expect("停用后不出现在菜谱列表", "GET",
                                  "/recipes?keyword=%s&page=1&size=50" % quote(custom_name), 200,
                                  token=token_a)
    check("停用后菜谱列表不含该菜品",
          not any(item["id"] == custom_id for item in normal_after_disable["records"]),
          normal_after_disable)
    expect("停用菜品详情仍可查看", "GET", "/recipes/%d" % custom_id, 200, token=token_a)
    expect("重新启用菜谱", "PATCH", "/recipes/%d/status" % custom_id, 200,
           {"status": "ENABLED"}, token_a)

    expect("菜谱不可见食材返回 40401", "POST", "/recipes", 404,
           dict(custom_body, ingredients=[{"ingredientId": 999999, "quantity": 1}]),
           token_a, code=40401)
    expect("菜谱重复食材返回 40001", "POST", "/recipes", 400,
           dict(custom_body, ingredients=[{"ingredientId": ingredient_id["番茄"], "quantity": 1},
                                          {"ingredientId": ingredient_id["番茄"], "quantity": 2}]),
           token_a, code=40001)
    expect("菜谱数量为 0 返回 40001", "POST", "/recipes", 400,
           dict(custom_body, ingredients=[{"ingredientId": ingredient_id["番茄"], "quantity": 0}]),
           token_a, code=40001)
    expect("跨空间查看菜谱返回 40401", "GET", "/recipes/%d" % custom_id, 404,
           token=token_e, code=40401)
    expect("跨空间编辑菜谱返回 40401", "PUT", "/recipes/%d" % custom_id, 404,
           edit_body, token_e, code=40401)
    expect("跨空间停用菜谱返回 40401", "PATCH", "/recipes/%d/status" % custom_id, 404,
           {"status": "DISABLED"}, token_e, code=40401)

    custom_plan_body = {
        "planDate": (TODAY + timedelta(days=6)).isoformat(),
        "servings": 2,
        "items": [{"recipeId": custom_id}]
    }
    custom_plan = expect("菜谱加入计划", "POST", "/meal-plans", 200,
                         custom_plan_body, token_a)
    expect("菜谱计划确认", "POST", "/meal-plans/%d/confirm" % custom_plan["id"], 200,
           {"version": 0}, token_a)
    custom_shop = expect("菜谱生成清单", "POST",
                         "/meal-plans/%d/shopping-list" % custom_plan["id"], 200,
                         token=token_a)
    custom_items = {item["name"]: item for item in custom_shop["items"]}
    check("菜谱清单按配方生成", len(custom_shop["items"]) == 1
          and custom_items["番茄"]["requiredQty"] == 250.0, custom_shop["items"])

    expect("跨空间删除菜谱返回 40401", "DELETE", "/recipes/%d" % custom_id, 404,
           token=token_e, code=40401)
    expect("被计划使用的菜谱不可删除", "DELETE", "/recipes/%d" % custom_id, 409,
           token=token_a, code=40903)

    doomed_body = dict(custom_body, name=custom_name + "待删除",
                       imageUrl=None,
                       ingredients=[{"ingredientId": ingredient_id["番茄"], "quantity": 100}])
    doomed = expect("创建待删除菜谱", "POST", "/recipes", 200, doomed_body, token_a)
    expect("删除菜谱", "DELETE", "/recipes/%d" % doomed["id"], 200, token=token_a)
    expect("删除后详情返回 40401", "GET", "/recipes/%d" % doomed["id"], 404,
           token=token_a, code=40401)
    recipes_after_delete = expect("删除后菜谱列表", "GET",
                                  "/recipes?page=1&size=50", 200, token=token_a)
    check("删除后菜谱列表不含该菜品",
          not any(item["id"] == doomed["id"] for item in recipes_after_delete["records"]),
          recipes_after_delete)

    used_category = next(item for item in category_list if item["name"] == "主食")
    expect("分类下有菜品不可删除", "DELETE",
           "/recipe-categories/%d" % used_category["id"], 409,
           token=token_a, code=40903)
    expect("删除未使用分类", "DELETE", "/recipe-categories/%d" % baking["id"], 200,
           token=token_a)
    categories_after = expect("删除后分类列表", "GET", "/recipe-categories", 200,
                              token=token_a)
    check("删除后分类列表不含烘焙",
          not any(item["name"] == "烘焙" for item in categories_after), categories_after)

    tomato_ingredient = next(item for item in ingredients if item["name"] == "番茄")
    expect("被菜谱使用的食材不可删除", "DELETE",
           "/ingredients/%d" % tomato_ingredient["id"], 409, token=token_a, code=40903)
    expect("被引用食材不可修改单位", "PUT",
           "/ingredients/%d" % tomato_ingredient["id"], 409, {
               "name": "番茄",
               "category": "VEGETABLE",
               "unit": "个",
               "pantry": False
           }, token_a, code=40903)

    # ---------- 10.1 冰箱 ----------
    expiring_date = (TODAY + timedelta(days=2)).isoformat()
    fridge_ingredient = expect("创建冰箱测试食材", "POST", "/ingredients", 200, {
        "name": "冰箱测试食材" + RUN,
        "category": "OTHER",
        "unit": "个",
        "pantry": False
    }, token_a)
    fridge_ingredient_id = fridge_ingredient["id"]
    fridge_item = expect("存入冰箱", "POST", "/fridge/items", 200, {
        "ingredientId": fridge_ingredient_id,
        "quantity": 2,
        "expiryDate": expiring_date
    }, token_a)
    fridge_item_id = fridge_item["id"]
    check("冰箱临期状态", fridge_item["status"] == "EXPIRING"
          and fridge_item["daysLeft"] == 2, fridge_item)
    check("冰箱默认放入冷藏区", fridge_item.get("zone") == "REFRIGERATED", fridge_item)
    overview = expect("冰箱概览", "GET", "/fridge", 200, token=token_a)
    check("冰箱总数与临期数", overview["total"] == 1
          and overview["expiringCount"] == 1, overview)
    expect("冰箱重复食材返回 40001", "POST", "/fridge/items", 400, {
        "ingredientId": fridge_ingredient_id,
        "quantity": 1
    }, token_a, code=40001)
    updated_fridge = expect("编辑冰箱食材", "PUT",
                            "/fridge/items/%d" % fridge_item_id, 200,
                            {"category": "SEASONING", "zone": "FROZEN",
                             "quantity": 3, "expiryDate": None}, token_a)
    check("编辑冰箱数量/保质期/分类/冷冻区", updated_fridge["quantity"] == 3.0
          and updated_fridge["category"] == "SEASONING"
          and updated_fridge["zone"] == "FROZEN"
          and updated_fridge["status"] == "UNKNOWN", updated_fridge)
    expect("冰箱食材被引用不可删除", "DELETE",
           "/ingredients/%d" % fridge_ingredient_id, 409, token=token_a, code=40903)
    expect("从冰箱取出", "DELETE", "/fridge/items/%d" % fridge_item_id, 200,
           token=token_a)
    expect("删除冰箱测试食材", "DELETE",
           "/ingredients/%d" % fridge_ingredient_id, 200, token=token_a)

    tomato_fridge = expect("番茄存入冰箱", "POST", "/fridge/items", 200, {
        "ingredientId": tomato_ingredient["id"],
        "quantity": 2,
        "expiryDate": expiring_date
    }, token_a)
    suggestion_overview = expect("冰箱推荐", "GET", "/fridge", 200, token=token_a)
    check("冰箱推荐包含可用菜谱", len(suggestion_overview["suggestions"]) > 0,
          suggestion_overview["suggestions"])
    if suggestion_overview["suggestions"]:
        suggestion = suggestion_overview["suggestions"][0]
        check("冰箱推荐匹配度为百分比",
              0 < suggestion["coverage"] <= 100
              and suggestion["matched"] <= suggestion["total"], suggestion)
    expect("取出番茄", "DELETE", "/fridge/items/%d" % tomato_fridge["id"], 200,
           token=token_a)

    direct_name = "冰箱直建食材" + RUN
    direct = expect("冰箱直接新增食材", "POST", "/fridge/items", 200, {
        "ingredientName": direct_name,
        "category": "OTHER",
        "unit": "个",
        "quantity": 1
    }, token_a)
    check("冰箱直接新增返回食材名", direct["name"] == direct_name, direct)
    direct_overview = expect("冰箱直建概览", "GET", "/fridge", 200, token=token_a)
    check("冰箱直建食材已在库存",
          any(item["id"] == direct["id"] for item in direct_overview["items"]),
          direct_overview["items"])
    expect("取出直建食材", "DELETE", "/fridge/items/%d" % direct["id"], 200,
           token=token_a)
    direct_ingredients = expect("直建食材进入食材库", "GET", "/ingredients", 200,
                                token=token_a)
    direct_ingredient = next(item for item in direct_ingredients
                             if item["name"] == direct_name)
    expect("删除直建食材", "DELETE",
           "/ingredients/%d" % direct_ingredient["id"], 200, token=token_a)

    # 未知路由统一 JSON
    status, payload = request("GET", "/not-exist", token=token_a)
    check("未知路由返回统一 JSON 40401", status == 404 and payload.get("code") == 40401,
          (status, payload))

    # ---------- 10.5 退出空间 / 移除成员 ----------
    leave_a, _ = login("leave" + RUN + "a", "退出甲")
    leave_b, _ = login("leave" + RUN + "b", "退出乙")
    me_b = expect("退出用例：乙查看身份", "GET", "/users/me", 200, token=leave_b)

    space_leave = expect("退出用例：甲创建空间", "POST", "/spaces", 200,
                         {"name": "退出测试空间"}, token=leave_a)
    old_code = space_leave["inviteCode"]
    expect("退出用例：乙加入空间", "POST", "/spaces/join", 200,
           {"inviteCode": old_code}, token=leave_b)

    removed = expect("创建者移除成员", "DELETE",
                     "/spaces/members/%d" % me_b["id"], 200, token=leave_a)
    check("移除后成员数回到 1", removed["memberCount"] == 1, removed)
    check("移除后邀请码已轮换", removed["inviteCode"] != old_code, removed)
    expect("被移除成员访问空间返回 40403", "GET", "/spaces/current", 404,
           code=40403, token=leave_b)
    expect("旧邀请码已失效", "POST", "/spaces/join", 404,
           {"inviteCode": old_code}, code=40402, token=leave_b)
    rejoined = expect("新邀请码可重新加入", "POST", "/spaces/join", 200,
                      {"inviteCode": removed["inviteCode"]}, token=leave_b)
    check("重新加入后成员数为 2", rejoined["memberCount"] == 2, rejoined)

    expect("成员退出空间", "POST", "/spaces/leave", 200, token=leave_b)
    after_leave = expect("成员退出后创建者仍可访问", "GET", "/spaces/current", 200,
                         token=leave_a)
    check("成员退出后剩余 1 人", after_leave["memberCount"] == 1, after_leave)
    expect("最后一人退出空间", "POST", "/spaces/leave", 200, token=leave_a)
    expect("空间解散后访问返回 40403", "GET", "/spaces/current", 404,
           code=40403, token=leave_a)
    check("退出用例用户仍可重新建空间",
          expect("退出后可再次创建空间", "POST", "/spaces", 200,
                 {"name": "退出后新空间"}, token=leave_a)["memberCount"] == 1)

    # ---------- 11. 结果 ----------
    print("\n================ 结果 ================")
    print("通过: %d，失败: %d" % (passed, len(failed)))
    if failed:
        for item in failed:
            print("  - " + item)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
