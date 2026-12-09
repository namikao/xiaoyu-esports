from __future__ import annotations

import re
import secrets
import sqlite3
from datetime import datetime, timedelta
from typing import Any

from fastapi import APIRouter, Depends, HTTPException, Query
from pydantic import BaseModel, Field

from app import app, db, now_iso, require_admin, require_user, CN_TZ

router = APIRouter()


# ---------------------------------------------------------------- 抽奖（积分 / 抽奖券）
LOTTERY_SCHEMA = """
CREATE TABLE IF NOT EXISTS lottery_prizes (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    mode TEXT NOT NULL DEFAULT 'free',
    name TEXT NOT NULL,
    kind TEXT NOT NULL DEFAULT 'none',
    value INTEGER NOT NULL DEFAULT 0,
    weight INTEGER NOT NULL DEFAULT 10,
    enabled INTEGER NOT NULL DEFAULT 1,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS lottery_cards (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    prize_id INTEGER NOT NULL,
    code TEXT NOT NULL UNIQUE,
    used_by INTEGER NOT NULL DEFAULT 0,
    used_at TEXT NOT NULL DEFAULT '',
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_cards_prize ON lottery_cards(prize_id, used_by);
CREATE TABLE IF NOT EXISTS lottery_logs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    mode TEXT NOT NULL,
    prize_name TEXT NOT NULL DEFAULT '',
    kind TEXT NOT NULL DEFAULT 'none',
    value INTEGER NOT NULL DEFAULT 0,
    cost INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_lottery_logs ON lottery_logs(user_id, id);
CREATE TABLE IF NOT EXISTS lottery_redeem_codes (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code TEXT NOT NULL UNIQUE,
    kind TEXT NOT NULL,
    value INTEGER NOT NULL,
    batch TEXT NOT NULL DEFAULT '',
    used_by INTEGER NOT NULL DEFAULT 0,
    used_at TEXT NOT NULL DEFAULT '',
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_redeem_code ON lottery_redeem_codes(code, used_by);
"""

LOTTERY_DEFAULT_PRIZES = [
    ("free", "谢谢参与", "none", 0, 40),
    ("free", "5 积分", "points", 5, 25),
    ("free", "10 积分", "points", 10, 15),
    ("free", "20 积分", "points", 20, 9),
    ("free", "1 张抽奖券", "tickets", 1, 6),
    ("free", "50 积分", "points", 50, 4),
    ("free", "100 积分", "points", 100, 1),
    ("paid", "谢谢参与", "none", 0, 26),
    ("paid", "10 积分", "points", 10, 22),
    ("paid", "1 张抽奖券", "tickets", 1, 18),
    ("paid", "50 积分", "points", 50, 14),
    ("paid", "5 张抽奖券", "tickets", 5, 9),
    ("paid", "200 积分", "points", 200, 7),
    ("paid", "实物周边", "physical", 0, 4),
    ("scratch", "谢谢参与", "none", 0, 20),
    ("scratch", "5 积分", "points", 5, 25),
    ("scratch", "10 积分", "points", 10, 20),
    ("scratch", "20 积分", "points", 20, 12),
    ("scratch", "1 张抽奖券", "tickets", 1, 10),
    ("scratch", "50 积分", "points", 50, 8),
    ("scratch", "100 积分", "points", 100, 4),
    ("scratch", "实物周边", "physical", 0, 1),
    ("box", "谢谢参与", "none", 0, 18),
    ("box", "10 积分", "points", 10, 22),
    ("box", "20 积分", "points", 20, 18),
    ("box", "50 积分", "points", 50, 14),
    ("box", "1 张抽奖券", "tickets", 1, 12),
    ("box", "100 积分", "points", 100, 8),
    ("box", "3 张抽奖券", "tickets", 3, 6),
    ("box", "实物周边", "physical", 0, 2),
]


def _init_lottery() -> None:
    with db() as conn:
        conn.executescript(LOTTERY_SCHEMA)
        cols = {r["name"] for r in conn.execute("PRAGMA table_info(users)").fetchall()}
        if "points" not in cols:
            conn.execute("ALTER TABLE users ADD COLUMN points INTEGER NOT NULL DEFAULT 0")
        if "tickets" not in cols:
            conn.execute("ALTER TABLE users ADD COLUMN tickets INTEGER NOT NULL DEFAULT 0")
        if "last_checkin" not in cols:
            conn.execute("ALTER TABLE users ADD COLUMN last_checkin TEXT NOT NULL DEFAULT ''")
        if "last_scratch_free" not in cols:
            conn.execute("ALTER TABLE users ADD COLUMN last_scratch_free TEXT NOT NULL DEFAULT ''")
        pcols = {r["name"] for r in conn.execute("PRAGMA table_info(lottery_prizes)").fetchall()}
        if "is_hidden" not in pcols:
            conn.execute("ALTER TABLE lottery_prizes ADD COLUMN is_hidden INTEGER NOT NULL DEFAULT 0")
        if conn.execute("SELECT COUNT(*) c FROM lottery_prizes").fetchone()["c"] == 0:
            t = now_iso()
            for mode, name, kind, value, weight in LOTTERY_DEFAULT_PRIZES:
                conn.execute(
                    "INSERT INTO lottery_prizes(mode, name, kind, value, weight, enabled,"
                    " sort_order, created_at, updated_at) VALUES (?,?,?,?,?,1,0,?,?)",
                    (mode, name, kind, value, weight, t, t),
                )
        # 补一套盲盒池
        if conn.execute("SELECT COUNT(*) c FROM lottery_prizes WHERE mode = 'box'").fetchone()["c"] == 0:
            t = now_iso()
            for mode, name, kind, value, weight in LOTTERY_DEFAULT_PRIZES:
                if mode != "box":
                    continue
                conn.execute(
                    "INSERT INTO lottery_prizes(mode, name, kind, value, weight, enabled,"
                    " sort_order, created_at, updated_at) VALUES (?,?,?,?,?,1,0,?,?)",
                    (mode, name, kind, value, weight, t, t),
                )
        # 老库里只有转盘奖品时，补一套刮刮乐池
        if conn.execute("SELECT COUNT(*) c FROM lottery_prizes WHERE mode = 'scratch'").fetchone()["c"] == 0:
            t = now_iso()
            for mode, name, kind, value, weight in LOTTERY_DEFAULT_PRIZES:
                if mode != "scratch":
                    continue
                conn.execute(
                    "INSERT INTO lottery_prizes(mode, name, kind, value, weight, enabled,"
                    " sort_order, created_at, updated_at) VALUES (?,?,?,?,?,1,0,?,?)",
                    (mode, name, kind, value, weight, t, t),
                )
        for k, v in (
            ("lottery_free_cost", "20"),
            ("lottery_paid_cost", "1"),
            ("lottery_checkin_points", "10"),
            ("lottery_scratch_cost", "1"),
            ("lottery_scratch_free_daily", "1"),
            ("lottery_box_cost", "1"),
            ("lottery_box_size", "12"),
        ):
            conn.execute(
                "INSERT OR IGNORE INTO app_config(k, v, updated_at) VALUES (?,?,?)", (k, v, now_iso())
            )


@app.on_event("startup")
def _lottery_startup() -> None:
    _init_lottery()


def _cfg_int(key: str, default: int) -> int:
    with db() as conn:
        row = conn.execute("SELECT v FROM app_config WHERE k = ?", (key,)).fetchone()
    try:
        return int(row["v"]) if row else default
    except (TypeError, ValueError):
        return default


class DrawIn(BaseModel):
    mode: str = Field(default="free", max_length=8)


class PrizeIn(BaseModel):
    mode: str = Field(default="free", max_length=8)
    name: str = Field(min_length=1, max_length=40)
    kind: str = Field(default="none", max_length=16)
    value: int = Field(default=0, ge=0, le=1_000_000)
    weight: int = Field(default=10, ge=1, le=1_000_000)
    enabled: bool = True
    sort_order: int = Field(default=0, ge=0, le=99999)
    is_hidden: int = Field(default=0, ge=0, le=1)


class GrantIn(BaseModel):
    user_id: int
    points: int = Field(default=0, ge=-1_000_000, le=1_000_000)
    tickets: int = Field(default=0, ge=-1_000_000, le=1_000_000)


def _wheel(conn: sqlite3.Connection, mode: str) -> dict[str, Any]:
    rows = conn.execute(
        "SELECT id, name, kind, value FROM lottery_prizes"
        " WHERE mode = ? AND enabled = 1 ORDER BY sort_order ASC, id ASC",
        (mode,),
    ).fetchall()
    items = [{"id": r["id"], "name": r["name"], "kind": r["kind"], "value": r["value"]} for r in rows]
    cost_key = "lottery_free_cost" if mode == "free" else "lottery_paid_cost"
    return {"cost": _cfg_int(cost_key, 20 if mode == "free" else 1), "items": items}


def _mask_nick(nick: str, email: str = "") -> str:
    n = (nick or (email or "").split("@")[0] or "").strip()
    if not n:
        return "神秘人"
    if len(n) <= 2:
        return n[:1] + "***"
    return n[:2] + "***"


def _take_card(conn: sqlite3.Connection, prize_id: int, user_id: int) -> str:
    """原子取一条未用卡密；没有就返回空串。"""
    for _ in range(3):
        row = conn.execute(
            "SELECT id, code FROM lottery_cards WHERE prize_id = ? AND used_by = 0 LIMIT 1",
            (prize_id,),
        ).fetchone()
        if row is None:
            return ""
        cur = conn.execute(
            "UPDATE lottery_cards SET used_by = ?, used_at = ? WHERE id = ? AND used_by = 0",
            (user_id, now_iso(), row["id"]),
        )
        if cur.rowcount == 1:
            return row["code"]
    return ""


def _last_winners(conn: sqlite3.Connection, limit: int = 12) -> list[dict[str, Any]]:
    cutoff = (datetime.now(CN_TZ) - timedelta(hours=24)).strftime("%Y-%m-%d %H:%M:%S")
    rows = conn.execute(
        "SELECT l.prize_name, l.kind, l.created_at, u.nick, u.email FROM lottery_logs l"
        " JOIN users u ON u.id = l.user_id WHERE l.kind != 'none' AND l.created_at >= ?"
        " ORDER BY l.id DESC LIMIT ?",
        (cutoff, limit),
    ).fetchall()
    return [
        {
            "nick": _mask_nick(r["nick"], r["email"]),
            "prize": r["prize_name"],
            "kind": r["kind"],
            "created_at": r["created_at"],
        }
        for r in rows
    ]


@router.get("/api/v1/lottery")
def lottery_info(user: sqlite3.Row = Depends(require_user)) -> dict[str, Any]:
    today = datetime.now(CN_TZ).strftime("%Y-%m-%d")
    with db() as conn:
        row = conn.execute(
            "SELECT points, tickets, last_checkin, last_scratch_free FROM users WHERE id = ?",
            (user["id"],),
        ).fetchone()
        free = _wheel(conn, "free")
        paid = _wheel(conn, "paid")
        recent = conn.execute(
            "SELECT prize_name, created_at FROM lottery_logs WHERE user_id = ?"
            " AND kind != 'none' ORDER BY id DESC LIMIT 5",
            (user["id"],),
        ).fetchall()
        scratch_items = [
            {"id": r["id"], "name": r["name"], "kind": r["kind"], "value": r["value"]}
            for r in conn.execute(
                "SELECT id, name, kind, value FROM lottery_prizes"
                " WHERE mode = 'scratch' AND enabled = 1 ORDER BY sort_order ASC, id ASC"
            ).fetchall()
        ]
    return {
        "ok": True,
        "points": int(row["points"] or 0),
        "tickets": int(row["tickets"] or 0),
        "can_checkin": (row["last_checkin"] or "") != today,
        "checkin_reward": _cfg_int("lottery_checkin_points", 10),
        "free": free,
        "paid": paid,
        "scratch": {
            "cost": _cfg_int("lottery_scratch_cost", 1),
            "free_available": (row["last_scratch_free"] or "") != today
            and _cfg_int("lottery_scratch_free_daily", 1) > 0,
            "items": scratch_items,
        },
        "recent": [dict(r) for r in recent],
        "winners": _last_winners(conn),
    }


@router.post("/api/v1/lottery/checkin")
def lottery_checkin(user: sqlite3.Row = Depends(require_user)) -> dict[str, Any]:
    today = datetime.now(CN_TZ).strftime("%Y-%m-%d")
    reward = _cfg_int("lottery_checkin_points", 10)
    with db() as conn:
        row = conn.execute(
            "SELECT last_checkin, points FROM users WHERE id = ?", (user["id"],)
        ).fetchone()
        if (row["last_checkin"] or "") == today:
            raise HTTPException(status_code=409, detail="今天已经签过到了")
        points = int(row["points"] or 0) + reward
        conn.execute(
            "UPDATE users SET points = ?, last_checkin = ? WHERE id = ?", (points, today, user["id"])
        )
    return {"ok": True, "reward": reward, "points": points}


def _pick_prize(rows: list[sqlite3.Row]) -> sqlite3.Row:
    total = sum(max(1, int(r["weight"] or 1)) for r in rows)
    hit = secrets.randbelow(total)
    acc = 0
    for r in rows:
        acc += max(1, int(r["weight"] or 1))
        if hit < acc:
            return r
    return rows[-1]


@router.post("/api/v1/lottery/draw")
def lottery_draw(payload: DrawIn, user: sqlite3.Row = Depends(require_user)) -> dict[str, Any]:
    mode = payload.mode if payload.mode in ("free", "paid") else "free"
    cost = _cfg_int("lottery_free_cost" if mode == "free" else "lottery_paid_cost", 20 if mode == "free" else 1)
    t = now_iso()
    with db() as conn:
        me = conn.execute("SELECT points, tickets FROM users WHERE id = ?", (user["id"],)).fetchone()
        points, tickets = int(me["points"] or 0), int(me["tickets"] or 0)
        if mode == "free" and points < cost:
            raise HTTPException(status_code=400, detail=f"积分不够，还差 {cost - points} 积分")
        if mode == "paid" and tickets < cost:
            raise HTTPException(status_code=400, detail="抽奖券不够，先去抽免费转盘或找客服买")
        rows = conn.execute(
            "SELECT * FROM lottery_prizes WHERE mode = ? AND enabled = 1"
            " ORDER BY sort_order ASC, id ASC",
            (mode,),
        ).fetchall()
        if not rows:
            raise HTTPException(status_code=400, detail="这个转盘还没配置奖品")
        prize = _pick_prize(rows)
        kind = prize["kind"] or "none"
        value = int(prize["value"] or 0)
        code = ""
        if kind == "card":
            code = _take_card(conn, prize["id"], user["id"])
            if not code:
                kind, value = "none", 0
        # 原子扣费：并发抽奖不会扣穿
        if mode == "free":
            cur = conn.execute(
                "UPDATE users SET points = points - ? WHERE id = ? AND points >= ?",
                (cost, user["id"], cost),
            )
        else:
            cur = conn.execute(
                "UPDATE users SET tickets = tickets - ? WHERE id = ? AND tickets >= ?",
                (cost, user["id"], cost),
            )
        if cur.rowcount == 0:
            raise HTTPException(status_code=400, detail="余额不足")
        if kind == "points":
            conn.execute("UPDATE users SET points = points + ? WHERE id = ?", (value, user["id"]))
        elif kind == "tickets":
            conn.execute("UPDATE users SET tickets = tickets + ? WHERE id = ?", (value, user["id"]))
        bal = conn.execute("SELECT points, tickets FROM users WHERE id = ?", (user["id"],)).fetchone()
        points, tickets = int(bal["points"] or 0), int(bal["tickets"] or 0)
        conn.execute(
            "INSERT INTO lottery_logs(user_id, mode, prize_name, kind, value, cost, created_at)"
            " VALUES (?,?,?,?,?,?,?)",
            (user["id"], mode, prize["name"], kind, value, cost, t),
        )
        index = [r["id"] for r in rows].index(prize["id"])
    return {
        "ok": True,
        "prize": {"id": prize["id"], "name": prize["name"], "kind": kind, "value": value, "code": code},
        "index": index,
        "points": points,
        "tickets": tickets,
    }


@router.post("/api/v1/lottery/scratch")
def lottery_scratch(user: sqlite3.Row = Depends(require_user)) -> dict[str, Any]:
    cost = _cfg_int("lottery_scratch_cost", 1)
    t = now_iso()
    with db() as conn:
        rows = conn.execute(
            "SELECT * FROM lottery_prizes WHERE mode = 'scratch' AND enabled = 1"
            " ORDER BY sort_order ASC, id ASC"
        ).fetchall()
        if not rows:
            raise HTTPException(status_code=400, detail="刮刮乐还没配置奖品")
        today = datetime.now(CN_TZ).strftime("%Y-%m-%d")
        me = conn.execute(
            "SELECT last_scratch_free FROM users WHERE id = ?", (user["id"],)
        ).fetchone()
        free_available = (me["last_scratch_free"] or "") != today and _cfg_int(
            "lottery_scratch_free_daily", 1
        ) > 0
        if free_available:
            cost = 0
            conn.execute(
                "UPDATE users SET last_scratch_free = ? WHERE id = ?", (today, user["id"])
            )
        else:
            cur = conn.execute(
                "UPDATE users SET tickets = tickets - ? WHERE id = ? AND tickets >= ?",
                (cost, user["id"], cost),
            )
            if cur.rowcount == 0:
                raise HTTPException(status_code=400, detail="今天免费次数用完了，抽奖券也不够")
        prize = _pick_prize(rows)
        kind = prize["kind"] or "none"
        value = int(prize["value"] or 0)
        code = ""
        if kind == "card":
            code = _take_card(conn, prize["id"], user["id"])
            if not code:
                kind, value = "none", 0
        if kind == "points":
            conn.execute("UPDATE users SET points = points + ? WHERE id = ?", (value, user["id"]))
        elif kind == "tickets":
            conn.execute("UPDATE users SET tickets = tickets + ? WHERE id = ?", (value, user["id"]))
        bal = conn.execute("SELECT points, tickets FROM users WHERE id = ?", (user["id"],)).fetchone()
        conn.execute(
            "INSERT INTO lottery_logs(user_id, mode, prize_name, kind, value, cost, created_at)"
            " VALUES (?,?,?,?,?,?,?)",
            (user["id"], "scratch", prize["name"], kind, value, cost, t),
        )
    return {
        "ok": True,
        "prize": {"id": prize["id"], "name": prize["name"], "kind": kind, "value": value, "code": code},
        "free": free_available,
        "cost": cost,
        "points": int(bal["points"] or 0),
        "tickets": int(bal["tickets"] or 0),
    }


# ---------------------------------------------------------------- 潮玩盲盒
BOX_SCHEMA = """
CREATE TABLE IF NOT EXISTS box_rounds (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    total INTEGER NOT NULL DEFAULT 0,
    hidden INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS box_slots (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    round_id INTEGER NOT NULL,
    no INTEGER NOT NULL,
    prize_id INTEGER NOT NULL DEFAULT 0,
    prize_name TEXT NOT NULL,
    kind TEXT NOT NULL DEFAULT 'none',
    value INTEGER NOT NULL DEFAULT 0,
    opened INTEGER NOT NULL DEFAULT 0,
    by_user INTEGER NOT NULL DEFAULT 0,
    opened_at TEXT NOT NULL DEFAULT ''
);
CREATE INDEX IF NOT EXISTS idx_box_slots ON box_slots(round_id, no);
"""


def _init_box_tables() -> None:
    with db() as conn:
        conn.executescript(BOX_SCHEMA)
        cols = {r["name"] for r in conn.execute("PRAGMA table_info(box_slots)").fetchall()}
        if "prize_id" not in cols:
            conn.execute("ALTER TABLE box_slots ADD COLUMN prize_id INTEGER NOT NULL DEFAULT 0")


@app.on_event("startup")
def _box_startup() -> None:
    _init_box_tables()


def _new_box_round(conn: sqlite3.Connection) -> sqlite3.Row:
    size = max(4, min(24, _cfg_int("lottery_box_size", 12)))
    prizes = conn.execute(
        "SELECT * FROM lottery_prizes WHERE mode = 'box' AND enabled = 1"
    ).fetchall()
    if not prizes:
        raise HTTPException(status_code=400, detail="盲盒还没配置奖品")
    t = now_iso()
    cur = conn.execute("INSERT INTO box_rounds(total, hidden, created_at) VALUES (?,0,?)", (size, t))
    round_id = cur.lastrowid
    hidden = 0
    for no in range(size):
        p = _pick_prize(prizes)
        if int(p["is_hidden"] or 0) == 1:
            hidden = 1
        conn.execute(
            "INSERT INTO box_slots(round_id, no, prize_id, prize_name, kind, value) VALUES (?,?,?,?,?,?)",
            (round_id, no, p["id"], p["name"], p["kind"], int(p["value"] or 0)),
        )
    conn.execute("UPDATE box_rounds SET hidden = ? WHERE id = ?", (hidden, round_id))
    return conn.execute("SELECT * FROM box_rounds WHERE id = ?", (round_id,)).fetchone()


def _current_round(conn: sqlite3.Connection) -> sqlite3.Row:
    r = conn.execute("SELECT * FROM box_rounds ORDER BY id DESC LIMIT 1").fetchone()
    if r is None:
        return _new_box_round(conn)
    opened = conn.execute(
        "SELECT COUNT(*) c FROM box_slots WHERE round_id = ? AND opened = 1", (r["id"],)
    ).fetchone()["c"]
    if opened >= int(r["total"]):
        return _new_box_round(conn)
    return r


class BoxOpenIn(BaseModel):
    no: int = Field(ge=0, le=64)


@router.get("/api/v1/box")
def box_info(user: sqlite3.Row = Depends(require_user)) -> dict[str, Any]:
    with db() as conn:
        r = _current_round(conn)
        rows = conn.execute(
            "SELECT s.no, s.opened, s.prize_name, s.by_user, u.nick, u.email FROM box_slots s"
            " LEFT JOIN users u ON u.id = s.by_user WHERE s.round_id = ? ORDER BY s.no",
            (r["id"],),
        ).fetchall()
        me = conn.execute("SELECT points, tickets FROM users WHERE id = ?", (user["id"],)).fetchone()
        opened = sum(1 for x in rows if x["opened"])
    slots = []
    for x in rows:
        if x["opened"]:
            nick = x["nick"] or (x["email"] or "").split("@")[0]
            slots.append(
                {
                    "no": x["no"],
                    "opened": 1,
                    "prize": x["prize_name"],
                    "by_me": x["by_user"] == user["id"],
                    "by": nick[:2] + "***" if nick else "",
                }
            )
        else:
            slots.append({"no": x["no"], "opened": 0})
    return {
        "ok": True,
        "round": {"id": r["id"], "total": r["total"], "opened": opened, "hidden": bool(r["hidden"])},
        "slots": slots,
        "cost": _cfg_int("lottery_box_cost", 1),
        "points": int(me["points"] or 0),
        "tickets": int(me["tickets"] or 0),
        "winners": _last_winners(conn),
    }


@router.post("/api/v1/box/open")
def box_open(payload: BoxOpenIn, user: sqlite3.Row = Depends(require_user)) -> dict[str, Any]:
    cost = _cfg_int("lottery_box_cost", 1)
    t = now_iso()
    with db() as conn:
        r = _current_round(conn)
        slot = conn.execute(
            "SELECT * FROM box_slots WHERE round_id = ? AND no = ?", (r["id"], payload.no)
        ).fetchone()
        if slot is None:
            raise HTTPException(status_code=404, detail="这个盒子不存在")
        if slot["opened"]:
            raise HTTPException(status_code=409, detail="这个盒子已经被拆了，换一个")
        cur = conn.execute(
            "UPDATE users SET tickets = tickets - ? WHERE id = ? AND tickets >= ?",
            (cost, user["id"], cost),
        )
        if cur.rowcount == 0:
            raise HTTPException(status_code=400, detail="抽奖券不够，先去转盘或找客服")
        conn.execute(
            "UPDATE box_slots SET opened = 1, by_user = ?, opened_at = ? WHERE id = ?",
            (user["id"], t, slot["id"]),
        )
        kind = slot["kind"] or "none"
        value = int(slot["value"] or 0)
        code = ""
        if kind == "card":
            code = _take_card(conn, slot["prize_id"], user["id"])
            if not code:
                kind, value = "none", 0
        if kind == "points":
            conn.execute("UPDATE users SET points = points + ? WHERE id = ?", (value, user["id"]))
        elif kind == "tickets":
            conn.execute("UPDATE users SET tickets = tickets + ? WHERE id = ?", (value, user["id"]))
        bal = conn.execute("SELECT points, tickets FROM users WHERE id = ?", (user["id"],)).fetchone()
        conn.execute(
            "INSERT INTO lottery_logs(user_id, mode, prize_name, kind, value, cost, created_at)"
            " VALUES (?,?,?,?,?,?,?)",
            (user["id"], "box", slot["prize_name"], kind, value, cost, t),
        )
        left = conn.execute(
            "SELECT COUNT(*) c FROM box_slots WHERE round_id = ? AND opened = 0", (r["id"],)
        ).fetchone()["c"]
    return {
        "ok": True,
        "no": payload.no,
        "prize": {"name": slot["prize_name"], "kind": kind, "value": value, "code": code},
        "hidden": bool(r["hidden"]),
        "left": left,
        "points": int(bal["points"] or 0),
        "tickets": int(bal["tickets"] or 0),
    }


# ---------------------------------------------------------------- 抽奖管理（后台）
@router.get("/api/admin/lottery/prizes")
def admin_lottery_prizes(_: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        rows = conn.execute(
            "SELECT * FROM lottery_prizes ORDER BY mode DESC, sort_order ASC, id ASC"
        ).fetchall()
        items = []
        for r in rows:
            item = dict(r)
            if (item.get("kind") or "") == "card":
                item["card_unused"] = conn.execute(
                    "SELECT COUNT(*) c FROM lottery_cards WHERE prize_id=? AND used_by=0", (r["id"],)
                ).fetchone()["c"]
                item["card_used"] = conn.execute(
                    "SELECT COUNT(*) c FROM lottery_cards WHERE prize_id=? AND used_by!=0", (r["id"],)
                ).fetchone()["c"]
            items.append(item)
    return {"ok": True, "items": items}


@router.post("/api/admin/lottery/prizes")
def admin_add_prize(payload: PrizeIn, _: str = Depends(require_admin)) -> dict[str, Any]:
    if payload.mode not in ("free", "paid", "scratch", "box"):
        raise HTTPException(status_code=400, detail="mode 只能是 free / paid / scratch / box")
    t = now_iso()
    with db() as conn:
        cur = conn.execute(
            "INSERT INTO lottery_prizes(mode, name, kind, value, weight, enabled, sort_order,"
            " is_hidden, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?)",
            (
                payload.mode, payload.name.strip(), payload.kind, payload.value,
                payload.weight, int(payload.enabled), payload.sort_order,
                int(payload.is_hidden), t, t,
            ),
        )
    return {"ok": True, "id": cur.lastrowid}


@router.put("/api/admin/lottery/prizes/{prize_id}")
def admin_update_prize(prize_id: int, payload: PrizeIn, _: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        cur = conn.execute(
            "UPDATE lottery_prizes SET mode=?, name=?, kind=?, value=?, weight=?, enabled=?,"
            " sort_order=?, is_hidden=?, updated_at=? WHERE id=?",
            (
                payload.mode, payload.name.strip(), payload.kind, payload.value,
                payload.weight, int(payload.enabled), payload.sort_order,
                int(payload.is_hidden), now_iso(), prize_id,
            ),
        )
    if cur.rowcount == 0:
        raise HTTPException(status_code=404, detail="奖品不存在")
    return {"ok": True}


@router.delete("/api/admin/lottery/prizes/{prize_id}")
def admin_del_prize(prize_id: int, _: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        conn.execute("DELETE FROM lottery_prizes WHERE id=?", (prize_id,))
    return {"ok": True}


@router.post("/api/admin/lottery/grant")
def admin_grant(payload: GrantIn, _: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        row = conn.execute("SELECT points, tickets FROM users WHERE id=?", (payload.user_id,)).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="用户不存在")
        points = max(0, int(row["points"] or 0) + payload.points)
        tickets = max(0, int(row["tickets"] or 0) + payload.tickets)
        conn.execute("UPDATE users SET points=?, tickets=? WHERE id=?", (points, tickets, payload.user_id))
    return {"ok": True, "points": points, "tickets": tickets}


@router.get("/api/admin/lottery/logs")
def admin_lottery_logs(
    limit: int = Query(default=100, ge=1, le=500),
    offset: int = Query(default=0, ge=0),
    _: str = Depends(require_admin),
) -> dict[str, Any]:
    with db() as conn:
        rows = conn.execute(
            "SELECT l.*, u.email, u.nick FROM lottery_logs l JOIN users u ON u.id = l.user_id"
            " ORDER BY l.id DESC LIMIT ? OFFSET ?",
            (limit, offset),
        ).fetchall()
        total = conn.execute("SELECT COUNT(*) c FROM lottery_logs").fetchone()["c"]
    return {"ok": True, "total": int(total), "items": [dict(r) for r in rows]}


# ---------------------------------------------------------------- 卡密池（后台）
class CardImportIn(BaseModel):
    prize_id: int
    text: str = Field(min_length=1, max_length=200_000)


@router.get("/api/admin/lottery/cards")
def admin_cards(prize_id: int, _: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        unused = conn.execute(
            "SELECT COUNT(*) c FROM lottery_cards WHERE prize_id=? AND used_by=0", (prize_id,)
        ).fetchone()["c"]
        used = conn.execute(
            "SELECT COUNT(*) c FROM lottery_cards WHERE prize_id=? AND used_by!=0", (prize_id,)
        ).fetchone()["c"]
    return {"ok": True, "prize_id": prize_id, "unused": unused, "used": used}


@router.post("/api/admin/lottery/cards")
def admin_import_cards(payload: CardImportIn, _: str = Depends(require_admin)) -> dict[str, Any]:
    """一行一条，自动去空白、去重。"""
    seen: set[str] = set()
    codes: list[str] = []
    for raw in payload.text.splitlines():
        code = re.sub(r"[\s\u3000]+", "", raw)
        if not code or code in seen:
            continue
        seen.add(code)
        codes.append(code)
    if not codes:
        raise HTTPException(status_code=400, detail="没有识别到卡密")
    t = now_iso()
    with db() as conn:
        prize = conn.execute(
            "SELECT id FROM lottery_prizes WHERE id=? AND kind='card'", (payload.prize_id,)
        ).fetchone()
        if prize is None:
            raise HTTPException(status_code=400, detail="这个奖品不是卡密类型")
        added = 0
        for code in codes:
            cur = conn.execute(
                "INSERT OR IGNORE INTO lottery_cards(prize_id, code, created_at) VALUES (?,?,?)",
                (payload.prize_id, code, t),
            )
            added += cur.rowcount
        unused = conn.execute(
            "SELECT COUNT(*) c FROM lottery_cards WHERE prize_id=? AND used_by=0", (payload.prize_id,)
        ).fetchone()["c"]
    return {"ok": True, "added": added, "duplicated": len(codes) - added, "unused": unused}


@router.delete("/api/admin/lottery/cards")
def admin_clear_cards(prize_id: int, _: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        conn.execute("DELETE FROM lottery_cards WHERE prize_id=? AND used_by=0", (prize_id,))
    return {"ok": True}


# ---------------------------------------------------------------- 兑换码
REDEEM_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"


def _new_redeem_code() -> str:
    raw = "".join(secrets.choice(REDEEM_ALPHABET) for _ in range(12))
    return "XY-" + "-".join(raw[i:i + 4] for i in range(0, 12, 4))


class RedeemGenIn(BaseModel):
    kind: str = Field(default="points", max_length=16)
    value: int = Field(ge=1, le=1_000_000)
    count: int = Field(default=1, ge=1, le=200)
    batch: str = Field(default="", max_length=40)


class RedeemIn(BaseModel):
    code: str = Field(min_length=4, max_length=40)


@router.post("/api/admin/lottery/redeems")
def admin_generate_redeems(payload: RedeemGenIn, _: str = Depends(require_admin)) -> dict[str, Any]:
    if payload.kind not in ("points", "tickets"):
        raise HTTPException(status_code=400, detail="kind 只能是 points / tickets")
    t = now_iso()
    items: list[dict[str, Any]] = []
    with db() as conn:
        for _ in range(payload.count):
            for _try in range(12):
                code = _new_redeem_code()
                cur = conn.execute(
                    "INSERT OR IGNORE INTO lottery_redeem_codes(code, kind, value, batch, created_at)"
                    " VALUES (?,?,?,?,?)",
                    (code, payload.kind, payload.value, payload.batch.strip(), t),
                )
                if cur.rowcount == 1:
                    items.append({"code": code, "kind": payload.kind, "value": payload.value})
                    break
    return {"ok": True, "batch": payload.batch.strip(), "items": items}


@router.get("/api/admin/lottery/redeems")
def admin_list_redeems(
    used: str = "all",
    limit: int = Query(default=200, ge=1, le=1000),
    _: str = Depends(require_admin),
) -> dict[str, Any]:
    where = ""
    if used == "0":
        where = " WHERE r.used_by = 0"
    elif used == "1":
        where = " WHERE r.used_by != 0"
    with db() as conn:
        rows = conn.execute(
            "SELECT r.*, u.nick, u.email FROM lottery_redeem_codes r"
            " LEFT JOIN users u ON u.id = r.used_by" + where +
            " ORDER BY r.id DESC LIMIT ?",
            (limit,),
        ).fetchall()
    items = []
    for r in rows:
        item = dict(r)
        item["used_nick"] = (r["nick"] or (r["email"] or "").split("@")[0]) if r["used_by"] else ""
        item.pop("nick", None)
        item.pop("email", None)
        items.append(item)
    return {"ok": True, "items": items}


@router.post("/api/v1/lottery/redeem")
def lottery_redeem(payload: RedeemIn, user: sqlite3.Row = Depends(require_user)) -> dict[str, Any]:
    code = re.sub(r"[\s\u3000]+", "", payload.code).upper()
    if not code:
        raise HTTPException(status_code=400, detail="请输入兑换码")
    t = now_iso()
    with db() as conn:
        row = conn.execute(
            "SELECT * FROM lottery_redeem_codes WHERE code = ? AND used_by = 0", (code,)
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="兑换码无效或已经被使用")
        cur = conn.execute(
            "UPDATE lottery_redeem_codes SET used_by = ?, used_at = ? WHERE id = ? AND used_by = 0",
            (user["id"], t, row["id"]),
        )
        if cur.rowcount == 0:
            raise HTTPException(status_code=409, detail="这个兑换码刚刚被用掉了")
        kind = row["kind"]
        value = int(row["value"])
        if kind == "points":
            conn.execute("UPDATE users SET points = points + ? WHERE id = ?", (value, user["id"]))
            label = f"兑换码 +{value} 积分"
        elif kind == "tickets":
            conn.execute("UPDATE users SET tickets = tickets + ? WHERE id = ?", (value, user["id"]))
            label = f"兑换码 +{value} 张抽奖券"
        else:
            raise HTTPException(status_code=400, detail="兑换码类型不正确")
        bal = conn.execute(
            "SELECT points, tickets FROM users WHERE id = ?", (user["id"],)
        ).fetchone()
        conn.execute(
            "INSERT INTO lottery_logs(user_id, mode, prize_name, kind, value, cost, created_at)"
            " VALUES (?,?,?,?,?,0,?)",
            (user["id"], "redeem", label, kind, value, t),
        )
    return {
        "ok": True,
        "kind": kind,
        "value": value,
        "points": int(bal["points"] or 0),
        "tickets": int(bal["tickets"] or 0),
    }


