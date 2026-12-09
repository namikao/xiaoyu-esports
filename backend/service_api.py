from __future__ import annotations

import base64
import hashlib
import json
import os
import sqlite3
import threading
import time
from typing import Any, Optional

import boto3
from botocore.config import Config as BotoConfig
from cryptography.fernet import Fernet
from fastapi import APIRouter, Depends, Header, HTTPException, Query
from pydantic import BaseModel, Field

from app import (
    app,
    db,
    now_iso,
    require_admin,
    require_user,
    _user_by_token,
    _token_of,
    _qq_of,
    _nick_or_default,
    get_secret,
    CHAT_ARCHIVE_ENV,
    CHAT_ARCHIVE_KEEP,
    CHAT_ARCHIVE_PREFIX,
)

router = APIRouter()
_s3 = None
_s3_lock = threading.Lock()


# ---------------------------------------------------------------- 客服（用户私信客服）
SERVICE_SCHEMA = """
CREATE TABLE IF NOT EXISTS service_agents (
    user_id INTEGER PRIMARY KEY,
    sort_order INTEGER NOT NULL DEFAULT 0,
    online INTEGER NOT NULL DEFAULT 1,
    created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS service_threads (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    agent_id INTEGER NOT NULL,
    last_message TEXT NOT NULL DEFAULT '',
    unread_user INTEGER NOT NULL DEFAULT 0,
    unread_agent INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    UNIQUE(user_id, agent_id)
);
CREATE TABLE IF NOT EXISTS service_messages (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    thread_id INTEGER NOT NULL,
    sender TEXT NOT NULL,
    body TEXT NOT NULL,
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_service_msg ON service_messages(thread_id, id);
"""

CHAT_ARCHIVE_SCHEMA = """
CREATE TABLE IF NOT EXISTS service_archives (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    thread_id INTEGER NOT NULL,
    s3_key TEXT NOT NULL,
    from_id INTEGER NOT NULL,
    to_id INTEGER NOT NULL,
    count INTEGER NOT NULL,
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_service_archives ON service_archives(thread_id, to_id);
"""


def _init_service_tables() -> None:
    with db() as conn:
        conn.executescript(SERVICE_SCHEMA)
        conn.executescript(CHAT_ARCHIVE_SCHEMA)
        mcols = {r["name"] for r in conn.execute("PRAGMA table_info(service_messages)").fetchall()}
        for col in ("read_user", "read_agent"):
            if col not in mcols:
                conn.execute(f"ALTER TABLE service_messages ADD COLUMN {col} INTEGER NOT NULL DEFAULT 1")
        tcols = {r["name"] for r in conn.execute("PRAGMA table_info(service_threads)").fetchall()}
        for col in ("read_user_upto", "read_agent_upto"):
            if col not in tcols:
                conn.execute(f"ALTER TABLE service_threads ADD COLUMN {col} INTEGER NOT NULL DEFAULT 0")


@app.on_event("startup")
def _service_startup() -> None:
    _init_service_tables()
    threading.Thread(target=_archive_loop, daemon=True).start()


def _insert_service_message(conn: sqlite3.Connection, thread_id: int, sender: str, body: str, t: str) -> int:
    read_user = 1 if sender == "user" else 0
    read_agent = 0 if sender == "user" else 1
    cur = conn.execute(
        "INSERT INTO service_messages(thread_id, sender, body, read_user, read_agent, created_at)"
        " VALUES (?,?,?,?,?,?)",
        (thread_id, sender, body, read_user, read_agent, t),
    )
    return int(cur.lastrowid)


def _archive_settings() -> dict[str, str]:
    vals: dict[str, str] = {}
    try:
        if CHAT_ARCHIVE_ENV.exists():
            for line in CHAT_ARCHIVE_ENV.read_text(encoding="utf-8").splitlines():
                line = line.strip()
                if not line or line.startswith("#") or "=" not in line:
                    continue
                k, v = line.split("=", 1)
                vals[k.strip()] = v.strip().strip('"').strip("'")
    except Exception:
        pass

    def pick(k: str, default: str = "") -> str:
        return os.environ.get(k) or vals.get(k) or default

    return {
        "endpoint": pick("S3_ENDPOINT", "https://cn-nb2.rains3.com"),
        "bucket": pick("S3_BUCKET", "11123"),
        "region": pick("S3_REGION", "cn-nb2"),
        "key": pick("S3_KEY"),
        "secret": pick("S3_SECRET"),
    }


def _archive_s3():
    global _s3
    if _s3 is not None:
        return _s3
    if boto3 is None:
        return None
    cfg = _archive_settings()
    if not cfg["key"] or not cfg["secret"]:
        return None
    with _s3_lock:
        if _s3 is None:
            _s3 = boto3.client(
                "s3",
                endpoint_url=cfg["endpoint"],
                aws_access_key_id=cfg["key"],
                aws_secret_access_key=cfg["secret"],
                region_name=cfg["region"],
                config=BotoConfig(signature_version="s3v4", s3={"addressing_style": "virtual"}),
            )
    return _s3


def _archive_fernet():
    if Fernet is None:
        return None
    raw = hashlib.sha256(("chat-archive:" + get_secret()).encode("utf-8")).digest()
    return Fernet(base64.urlsafe_b64encode(raw))


def _archive_chat_once() -> None:
    s3 = _archive_s3()
    box = _archive_fernet()
    if s3 is None or box is None:
        return
    cfg = _archive_settings()
    with db() as conn:
        threads = [int(r["id"]) for r in conn.execute("SELECT id FROM service_threads").fetchall()]
        for tid in threads:
            rows = conn.execute(
                "SELECT id, sender, body, read_user, read_agent, created_at FROM service_messages"
                " WHERE thread_id = ? ORDER BY id DESC LIMIT -1 OFFSET ?",
                (tid, CHAT_ARCHIVE_KEEP),
            ).fetchall()
            if not rows:
                continue
            rows = list(reversed(rows))
            payload = "\n".join(
                json.dumps(
                    {
                        "id": r["id"],
                        "sender": r["sender"],
                        "body": r["body"],
                        "read_user": r["read_user"],
                        "read_agent": r["read_agent"],
                        "created_at": r["created_at"],
                    },
                    ensure_ascii=False,
                )
                for r in rows
            ).encode("utf-8")
            key = f"{CHAT_ARCHIVE_PREFIX}/{tid}/{rows[0]['id']}-{rows[-1]['id']}.jsonl.enc"
            s3.put_object(Bucket=cfg["bucket"], Key=key, Body=box.encrypt(payload), ContentType="application/octet-stream")
            conn.execute(
                "INSERT INTO service_archives(thread_id, s3_key, from_id, to_id, count, created_at)"
                " VALUES (?,?,?,?,?,?)",
                (tid, key, rows[0]["id"], rows[-1]["id"], len(rows), now_iso()),
            )
            conn.executemany("DELETE FROM service_messages WHERE id = ?", [(r["id"],) for r in rows])


def _archive_loop() -> None:
    time.sleep(15)
    while True:
        try:
            _archive_chat_once()
        except Exception as e:
            print("[chat-archive]", e)
        time.sleep(6 * 3600)


def _qq_avatar(email: str) -> str:
    qq = _qq_of(email)
    return f"https://q1.qlogo.cn/g?b=sdk&nk={qq}&s=640" if qq else ""


def _agent_public(row: sqlite3.Row) -> dict[str, Any]:
    return {
        "id": row["user_id"],
        "nick": row["nick"] or _nick_or_default(row["email"], ""),
        "avatar": _qq_avatar(row["email"]),
        "online": bool(row["online"]),
    }


def _agent_or_404(conn: sqlite3.Connection, agent_id: int) -> sqlite3.Row:
    row = conn.execute(
        "SELECT a.user_id, a.sort_order, a.online, u.email, u.nick FROM service_agents a"
        " JOIN users u ON u.id = a.user_id WHERE a.user_id = ?",
        (agent_id,),
    ).fetchone()
    if row is None:
        raise HTTPException(status_code=404, detail="客服不存在")
    return row


class ServiceSendIn(BaseModel):
    agent_id: int
    body: str = Field(min_length=1, max_length=2000)


class ServiceReplyIn(BaseModel):
    thread_id: int
    body: str = Field(min_length=1, max_length=2000)


class AgentIn(BaseModel):
    user_id: int
    sort_order: int = Field(default=0, ge=0, le=99999)
    online: bool = True


@router.get("/api/v1/service/agents")
def service_agents(authorization: Optional[str] = Header(default=None)) -> dict[str, Any]:
    me = _user_by_token(_token_of(authorization)) if authorization else None
    with db() as conn:
        rows = conn.execute(
            "SELECT a.user_id, a.sort_order, a.online, u.email, u.nick FROM service_agents a"
            " JOIN users u ON u.id = a.user_id ORDER BY a.sort_order ASC, a.user_id ASC"
        ).fetchall()
        mine = None
        unread: dict[int, int] = {}
        last: dict[int, str] = {}
        if me is not None:
            mine = conn.execute(
                "SELECT 1 FROM service_agents WHERE user_id = ?", (me["id"],)
            ).fetchone()
            for t in conn.execute(
                "SELECT agent_id, unread_user, last_message FROM service_threads WHERE user_id = ?",
                (me["id"],),
            ).fetchall():
                aid = int(t["agent_id"])
                unread[aid] = int(t["unread_user"] or 0)
                last[aid] = t["last_message"] or ""
    items = []
    for r in rows:
        item = _agent_public(r)
        item["unread"] = unread.get(int(r["user_id"]), 0)
        item["last_message"] = last.get(int(r["user_id"]), "")
        items.append(item)
    data: dict[str, Any] = {"ok": True, "items": items}
    if me is not None:
        data["me"] = {"id": me["id"], "is_agent": mine is not None}
    return data


@router.get("/api/v1/service/chat")
def service_chat(
    agent_id: int,
    after_id: int = 0,
    user: sqlite3.Row = Depends(require_user),
) -> dict[str, Any]:
    with db() as conn:
        agent = _agent_or_404(conn, agent_id)
        thread = conn.execute(
            "SELECT * FROM service_threads WHERE user_id = ? AND agent_id = ?",
            (user["id"], agent_id),
        ).fetchone()
        if thread is None:
            return {"ok": True, "thread_id": 0, "items": [], "agent": _agent_public(agent)}
        rows = conn.execute(
            "SELECT id, sender, body, read_agent, created_at FROM service_messages"
            " WHERE thread_id = ? AND id > ? ORDER BY id",
            (thread["id"], after_id),
        ).fetchall()
        upto = conn.execute(
            "SELECT COALESCE(MAX(id), 0) c FROM service_messages"
            " WHERE thread_id = ? AND sender = 'agent'",
            (thread["id"],),
        ).fetchone()["c"]
        conn.execute(
            "UPDATE service_messages SET read_user = 1 WHERE thread_id = ? AND sender = 'agent'",
            (thread["id"],),
        )
        conn.execute(
            "UPDATE service_threads SET unread_user = 0, read_user_upto = ? WHERE id = ?",
            (int(upto), thread["id"]),
        )
        read_upto = int(thread["read_agent_upto"] or 0)
    items = []
    for r in rows:
        item = dict(r)
        item["read"] = 1 if r["sender"] == "agent" else int(r["read_agent"] or 0)
        item.pop("read_agent", None)
        items.append(item)
    return {
        "ok": True,
        "thread_id": thread["id"],
        "agent": _agent_public(agent),
        "read_upto": read_upto,
        "items": items,
    }


@router.post("/api/v1/service/chat")
def service_send(payload: ServiceSendIn, user: sqlite3.Row = Depends(require_user)) -> dict[str, Any]:
    t = now_iso()
    body = payload.body.strip()
    if not body:
        raise HTTPException(status_code=400, detail="消息不能为空")
    with db() as conn:
        _agent_or_404(conn, payload.agent_id)
        thread = conn.execute(
            "SELECT id FROM service_threads WHERE user_id = ? AND agent_id = ?",
            (user["id"], payload.agent_id),
        ).fetchone()
        if thread is None:
            cur = conn.execute(
                "INSERT INTO service_threads(user_id, agent_id, last_message, unread_user,"
                " unread_agent, created_at, updated_at) VALUES (?,?,?,0,1,?,?)",
                (user["id"], payload.agent_id, body[:80], t, t),
            )
            thread_id = cur.lastrowid
        else:
            thread_id = thread["id"]
            conn.execute(
                "UPDATE service_threads SET last_message=?, unread_agent=unread_agent+1, updated_at=?"
                " WHERE id=?",
                (body[:80], t, thread_id),
            )
        msg_id = _insert_service_message(conn, thread_id, "user", body, t)
    return {"ok": True, "thread_id": thread_id, "id": msg_id}


@router.get("/api/v1/service/inbox")
def service_inbox(user: sqlite3.Row = Depends(require_user)) -> dict[str, Any]:
    with db() as conn:
        agent = conn.execute("SELECT 1 FROM service_agents WHERE user_id = ?", (user["id"],)).fetchone()
        if agent is None:
            raise HTTPException(status_code=403, detail="你不是客服")
        rows = conn.execute(
            "SELECT t.id AS thread_id, t.user_id, t.last_message, t.unread_agent, t.updated_at,"
            " u.email, u.nick FROM service_threads t JOIN users u ON u.id = t.user_id"
            " WHERE t.agent_id = ? ORDER BY t.updated_at DESC LIMIT 100",
            (user["id"],),
        ).fetchall()
    items = []
    for r in rows:
        items.append(
            {
                "thread_id": r["thread_id"],
                "user_id": r["user_id"],
                "nick": r["nick"] or _nick_or_default(r["email"], ""),
                "avatar": _qq_avatar(r["email"]),
                "last_message": r["last_message"],
                "unread": r["unread_agent"],
                "updated_at": r["updated_at"],
            }
        )
    return {"ok": True, "items": items}


@router.get("/api/v1/service/inbox/messages")
def service_inbox_messages(
    thread_id: int,
    after_id: int = 0,
    user: sqlite3.Row = Depends(require_user),
) -> dict[str, Any]:
    with db() as conn:
        thread = conn.execute("SELECT * FROM service_threads WHERE id = ?", (thread_id,)).fetchone()
        if thread is None or thread["agent_id"] != user["id"]:
            raise HTTPException(status_code=404, detail="会话不存在")
        rows = conn.execute(
            "SELECT id, sender, body, read_user, created_at FROM service_messages"
            " WHERE thread_id = ? AND id > ? ORDER BY id",
            (thread_id, after_id),
        ).fetchall()
        upto = conn.execute(
            "SELECT COALESCE(MAX(id), 0) c FROM service_messages"
            " WHERE thread_id = ? AND sender = 'user'",
            (thread_id,),
        ).fetchone()["c"]
        conn.execute(
            "UPDATE service_messages SET read_agent = 1 WHERE thread_id = ? AND sender = 'user'",
            (thread_id,),
        )
        conn.execute(
            "UPDATE service_threads SET unread_agent = 0, read_agent_upto = ? WHERE id = ?",
            (int(upto), thread_id),
        )
        read_upto = int(thread["read_user_upto"] or 0)
    items = []
    for r in rows:
        item = dict(r)
        item["read"] = 1 if r["sender"] == "user" else int(r["read_user"] or 0)
        item.pop("read_user", None)
        items.append(item)
    return {"ok": True, "thread_id": thread_id, "read_upto": read_upto, "items": items}


@router.post("/api/v1/service/inbox/reply")
def service_inbox_reply(
    payload: ServiceReplyIn, user: sqlite3.Row = Depends(require_user)
) -> dict[str, Any]:
    t = now_iso()
    body = payload.body.strip()
    if not body:
        raise HTTPException(status_code=400, detail="消息不能为空")
    with db() as conn:
        thread = conn.execute(
            "SELECT * FROM service_threads WHERE id = ?", (payload.thread_id,)
        ).fetchone()
        if thread is None or thread["agent_id"] != user["id"]:
            raise HTTPException(status_code=404, detail="会话不存在")
        msg_id = _insert_service_message(conn, payload.thread_id, "agent", body, t)
        conn.execute(
            "UPDATE service_threads SET last_message=?, unread_user=unread_user+1, updated_at=?"
            " WHERE id=?",
            (body[:80], t, payload.thread_id),
        )
    return {"ok": True, "id": msg_id}


# ---------------------------------------------------------------- 客服管理（后台）
@router.get("/api/admin/service/agents")
def admin_service_agents(_: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        rows = conn.execute(
            "SELECT a.user_id, a.sort_order, a.online, a.created_at, u.email, u.nick"
            " FROM service_agents a JOIN users u ON u.id = a.user_id"
            " ORDER BY a.sort_order ASC, a.user_id ASC"
        ).fetchall()
    items = []
    for r in rows:
        item = _agent_public(r)
        item.update(sort_order=r["sort_order"], email=r["email"], created_at=r["created_at"])
        items.append(item)
    return {"ok": True, "items": items}


@router.get("/api/admin/users")
def admin_users(
    q: str = "",
    limit: int = Query(default=50, ge=1, le=200),
    _: str = Depends(require_admin),
) -> dict[str, Any]:
    with db() as conn:
        if q.strip():
            like = f"%{q.strip()}%"
            rows = conn.execute(
                "SELECT id, email, nick, created_at, points, tickets FROM users"
                " WHERE email LIKE ? OR nick LIKE ? ORDER BY id DESC LIMIT ?",
                (like, like, limit),
            ).fetchall()
        else:
            rows = conn.execute(
                "SELECT id, email, nick, created_at, points, tickets FROM users ORDER BY id DESC LIMIT ?",
                (limit,),
            ).fetchall()
        agents = {
            r["user_id"]: r
            for r in conn.execute("SELECT user_id, online, sort_order FROM service_agents").fetchall()
        }
    items = []
    for r in rows:
        items.append(
            {
                "id": r["id"],
                "email": r["email"],
                "nick": r["nick"] or _nick_or_default(r["email"], ""),
                "avatar": _qq_avatar(r["email"]),
                "created_at": r["created_at"],
                "is_agent": r["id"] in agents,
                "points": int(r["points"] or 0),
                "tickets": int(r["tickets"] or 0),
                "online": bool(agents[r["id"]]["online"]) if r["id"] in agents else False,
                "sort_order": int(agents[r["id"]]["sort_order"]) if r["id"] in agents else 0,
            }
        )
    return {"ok": True, "items": items}


@router.post("/api/admin/service/agents")
def admin_set_agent(payload: AgentIn, _: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        user = conn.execute("SELECT id FROM users WHERE id = ?", (payload.user_id,)).fetchone()
        if user is None:
            raise HTTPException(status_code=404, detail="用户不存在")
        conn.execute(
            "INSERT INTO service_agents(user_id, sort_order, online, created_at) VALUES (?,?,?,?)"
            " ON CONFLICT(user_id) DO UPDATE SET sort_order=excluded.sort_order, online=excluded.online",
            (payload.user_id, int(payload.sort_order), int(payload.online), now_iso()),
        )
    return {"ok": True}


@router.delete("/api/admin/service/agents/{user_id}")
def admin_del_agent(user_id: int, _: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        conn.execute("DELETE FROM service_agents WHERE user_id = ?", (user_id,))
    return {"ok": True}


# 抽奖 / 兑换路由已拆分到 lottery_api.py，见文件末尾 include_router

# ---------------------------------------------------------------- 客服会话（后台）
def _nick_of(nick: str, email: str) -> str:
    return nick or (email or "").split("@")[0]


@router.get("/api/admin/service/threads")
def admin_service_threads(
    limit: int = Query(default=100, ge=1, le=300), _: str = Depends(require_admin)
) -> dict[str, Any]:
    with db() as conn:
        rows = conn.execute(
            "SELECT t.*, u.nick AS user_nick, u.email AS user_email,"
            " a.nick AS agent_nick, a.email AS agent_email"
            " FROM service_threads t JOIN users u ON u.id = t.user_id"
            " JOIN users a ON a.id = t.agent_id ORDER BY t.updated_at DESC LIMIT ?",
            (limit,),
        ).fetchall()
    items = [
        {
            "id": r["id"],
            "user_id": r["user_id"],
            "agent_id": r["agent_id"],
            "user_nick": _nick_of(r["user_nick"], r["user_email"]),
            "agent_nick": _nick_of(r["agent_nick"], r["agent_email"]),
            "last_message": r["last_message"],
            "unread": r["unread_agent"],
            "updated_at": r["updated_at"],
        }
        for r in rows
    ]
    return {"ok": True, "items": items}


@router.get("/api/admin/service/messages")
def admin_service_messages(thread_id: int, _: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        if conn.execute("SELECT id FROM service_threads WHERE id=?", (thread_id,)).fetchone() is None:
            raise HTTPException(status_code=404, detail="会话不存在")
        rows = conn.execute(
            "SELECT id, sender, body, read_user, created_at FROM service_messages WHERE thread_id=? ORDER BY id",
            (thread_id,),
        ).fetchall()
        upto = conn.execute(
            "SELECT COALESCE(MAX(id), 0) c FROM service_messages WHERE thread_id=? AND sender='user'",
            (thread_id,),
        ).fetchone()["c"]
        conn.execute("UPDATE service_messages SET read_agent=1 WHERE thread_id=? AND sender='user'", (thread_id,))
        conn.execute(
            "UPDATE service_threads SET unread_agent=0, read_agent_upto=? WHERE id=?",
            (int(upto), thread_id),
        )
    items = []
    for r in rows:
        item = dict(r)
        item["read"] = 1 if r["sender"] == "user" else int(r["read_user"] or 0)
        item.pop("read_user", None)
        items.append(item)
    return {"ok": True, "items": items}


class ServiceAdminReplyIn(BaseModel):
    thread_id: int
    body: str = Field(min_length=1, max_length=2000)


@router.post("/api/admin/service/reply")
def admin_service_reply(payload: ServiceAdminReplyIn, _: str = Depends(require_admin)) -> dict[str, Any]:
    body = payload.body.strip()
    if not body:
        raise HTTPException(status_code=400, detail="消息不能为空")
    t = now_iso()
    with db() as conn:
        if conn.execute("SELECT id FROM service_threads WHERE id=?", (payload.thread_id,)).fetchone() is None:
            raise HTTPException(status_code=404, detail="会话不存在")
        _insert_service_message(conn, payload.thread_id, "agent", body, t)
        conn.execute(
            "UPDATE service_threads SET last_message=?, unread_user=unread_user+1, updated_at=? WHERE id=?",
            (body[:80], t, payload.thread_id),
        )
    return {"ok": True}


# 抽奖 / 兑换模块（放在最后导入，避免和 app 的 db/auth 工具循环依赖）
from lottery_api import router as _lottery_router  # noqa: E402

app.include_router(_lottery_router)
