#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
小雨电竞 · 后端服务 (FastAPI + SQLite)
------------------------------------------------
一个文件起全套：官方公告 / App 配置 / 意见反馈 / 客服私信 / 抽奖 / 后台管理面板。

运行:
    uvicorn app:app --host 0.0.0.0 --port 8080

环境变量:
    ADMIN_PASSWORD   后台管理密码（必须由 systemd/环境变量提供，仓库不含默认值）
    DB_PATH          数据库路径，默认 ./data/211.db
    SECRET_KEY       会话签名密钥，默认随机生成并持久化到数据库
    PORT             监听端口，默认 8080
"""
from __future__ import annotations

import base64
import hashlib
import hmac
import os
import re
import secrets
import sqlite3
import time
import json
import threading
from datetime import datetime, timezone, timedelta
from pathlib import Path
from typing import Any, Optional

try:
    import boto3
    from botocore.config import Config as BotoConfig
except Exception:
    boto3 = None
try:
    from cryptography.fernet import Fernet
except Exception:
    Fernet = None

from fastapi import Cookie, Depends, FastAPI, File, Header, HTTPException, Query, Request, Response, UploadFile
from fastapi.responses import FileResponse, JSONResponse, RedirectResponse
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

BASE_DIR = Path(__file__).resolve().parent
DB_PATH = Path(os.environ.get("DB_PATH", BASE_DIR / "data" / "211.db"))
SO_DIR = Path(os.environ.get("SO_DIR", BASE_DIR / "data" / "so"))
APK_DIR = Path(os.environ.get("APK_DIR", BASE_DIR / "data" / "apk"))
MODULE_PACKAGE = "com.debuggc.module"
ADMIN_PASSWORD = os.environ["ADMIN_PASSWORD"]  # 无默认值：本地跑必须 export
SMTP_USER = os.environ.get("SMTP_USER", "")   # 例如 123456@qq.com
SMTP_PASS = os.environ.get("SMTP_PASS", "")   # QQ 邮箱「授权码」，不是登录密码
SMTP_HOST = os.environ.get("SMTP_HOST", "smtp.qq.com")
SMTP_PORT = int(os.environ.get("SMTP_PORT", "465"))
LAST_MAIL_ERROR = ""  # 最近一次发信失败原因
COOKIE_NAME = "sid"
SESSION_DAYS = 7
CN_TZ = timezone(timedelta(hours=8))

# 聊天归档：旧消息写对象存储（加密），数据库只留最近 CHAT_ARCHIVE_KEEP 条
CHAT_ARCHIVE_ENV = Path(os.environ.get("CHAT_S3_ENV", "/opt/xiaoyu-console/.env"))
CHAT_ARCHIVE_PREFIX = os.environ.get("CHAT_S3_PREFIX", "xiaoyu/chat").strip("/")
CHAT_ARCHIVE_KEEP = max(50, int(os.environ.get("CHAT_ARCHIVE_KEEP", "300")))
_s3 = None
_s3_lock = threading.Lock()


# --------------------------------------------------------------------------- 数据库
def now_iso() -> str:
    return datetime.now(CN_TZ).strftime("%Y-%m-%d %H:%M:%S")


def db() -> sqlite3.Connection:
    DB_PATH.parent.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA journal_mode=WAL")
    return conn


SCHEMA = """
CREATE TABLE IF NOT EXISTS meta (
    k TEXT PRIMARY KEY,
    v TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS announcements (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    title TEXT NOT NULL,
    summary TEXT NOT NULL DEFAULT '',
    content TEXT NOT NULL DEFAULT '',
    published INTEGER NOT NULL DEFAULT 1,
    pinned INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS app_config (
    k TEXT PRIMARY KEY,
    v TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS feedback (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    device_id TEXT NOT NULL DEFAULT '',
    app_version TEXT NOT NULL DEFAULT '',
    category TEXT NOT NULL DEFAULT '其他',
    contact TEXT NOT NULL DEFAULT '',
    content TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'open',
    reply TEXT NOT NULL DEFAULT '',
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS sessions (
    token TEXT PRIMARY KEY,
    created_at INTEGER NOT NULL,
    expires_at INTEGER NOT NULL
);
"""

SOCIAL_SCHEMA = """
CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    email TEXT NOT NULL UNIQUE,
    nick TEXT NOT NULL DEFAULT '',
    pwd_hash TEXT NOT NULL,
    last_seen TEXT NOT NULL DEFAULT '',
    created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS user_tokens (
    token TEXT PRIMARY KEY,
    user_id INTEGER NOT NULL,
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_tokens_user ON user_tokens(user_id);
CREATE TABLE IF NOT EXISTS settings (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS email_codes (
    email TEXT PRIMARY KEY,
    code TEXT NOT NULL,
    expires_at INTEGER NOT NULL,
    sent_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS start_modules (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    title TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    badge INTEGER NOT NULL DEFAULT 0,
    online INTEGER NOT NULL DEFAULT 1,
    sort_order INTEGER NOT NULL DEFAULT 0,
    published INTEGER NOT NULL DEFAULT 1,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_start_modules_sort ON start_modules(sort_order, id);
"""

DEFAULT_ANNOUNCEMENT = (
    "致亲爱的用户家人们",
    "服务器在升级哦，你们反馈的卡顿，官方自掏腰包更换更快更流畅的服务器供家人们使用，"
    "谢谢各位朋友们的支持，你们发的短视频我们都看到了，每一条建议我们都在认真核对。",
    "致亲爱的用户家人们：\n\n"
    "最近大家反馈的卡顿问题，我们已经确认为服务器带宽与节点线路导致的，"
    "官方自掏腰包把服务器整体升级到更高规格、更快更稳定的线路，预计近几日完成切换，"
    "期间可能会有短暂波动，请大家耐心等待。\n\n"
    "谢谢各位朋友们的支持，你们发的短视频和每一条留言我们都看到了。"
    "后续我们会把公告、反馈、聊天等功能逐步接到这里，做到「有问题当场提，有更新第一时间知道」。\n\n"
    "—— 小雨电竞 运营组",
)

DEFAULT_CONFIG = {
    "app_min_version": "1",
    "announcement_sound": "0",
    "shop_url": "https://www.391fk.com/shop/ams",
    "notice_tip": "",
    # 破晓参数/教学：App 用内置浏览器打开；空字符串表示隐藏入口。
    "tutorial_url": "https://share.feijipan.com/s/gUy7qCeY",
    # 可直接播放的托管教学页（App 里「直接看」用这个）。
    "tutorial_mirror_url": "http://189.105.81.196:8081/tutorial.html",
}


def _ensure_start_module_so_columns(conn: sqlite3.Connection) -> None:
    cols = {r["name"] for r in conn.execute("PRAGMA table_info(start_modules)").fetchall()}
    if "so_name" not in cols:
        conn.execute("ALTER TABLE start_modules ADD COLUMN so_name TEXT NOT NULL DEFAULT ''")
    if "so_stored" not in cols:
        conn.execute("ALTER TABLE start_modules ADD COLUMN so_stored TEXT NOT NULL DEFAULT ''")
    if "apk_stored" not in cols:
        conn.execute("ALTER TABLE start_modules ADD COLUMN apk_stored TEXT NOT NULL DEFAULT ''")


def init_db() -> None:
    SO_DIR.mkdir(parents=True, exist_ok=True)
    APK_DIR.mkdir(parents=True, exist_ok=True)
    with db() as conn:
        conn.executescript(SCHEMA)
        conn.executescript(SOCIAL_SCHEMA)
        _ensure_start_module_so_columns(conn)
        row = conn.execute("SELECT COUNT(*) c FROM announcements").fetchone()
        if row["c"] == 0:
            t = now_iso()
            conn.execute(
                "INSERT INTO announcements(title, summary, content, published, pinned, created_at, updated_at)"                " VALUES (?,?,?,1,1,?,?)",
                (DEFAULT_ANNOUNCEMENT[0], DEFAULT_ANNOUNCEMENT[1], DEFAULT_ANNOUNCEMENT[2], t, t),
            )
        for k, v in DEFAULT_CONFIG.items():
            conn.execute(
                "INSERT OR IGNORE INTO app_config(k, v, updated_at) VALUES (?,?,?)", (k, v, now_iso())
            )
        if conn.execute("SELECT v FROM meta WHERE k='secret'").fetchone() is None:
            conn.execute(
                "INSERT INTO meta(k, v) VALUES ('secret', ?)", (secrets.token_hex(32),)
            )


def get_secret() -> str:
    with db() as conn:
        row = conn.execute("SELECT v FROM meta WHERE k='secret'").fetchone()
        return row["v"] if row else ""


# --------------------------------------------------------------------------- 鉴权
def issue_session() -> tuple[str, int]:
    token = secrets.token_urlsafe(32)
    created = int(time.time())
    expires = created + SESSION_DAYS * 86400
    with db() as conn:
        conn.execute(
            "INSERT INTO sessions(token, created_at, expires_at) VALUES (?,?,?)",
            (token, created, expires),
        )
        conn.execute("DELETE FROM sessions WHERE expires_at < ?", (created,))
    return token, expires


def check_session(sid: Optional[str]) -> bool:
    if not sid:
        return False
    with db() as conn:
        row = conn.execute("SELECT expires_at FROM sessions WHERE token=?", (sid,)).fetchone()
    return bool(row and row["expires_at"] > time.time())


SERVICE_KEY = os.environ.get("SERVICE_KEY", "")  # 控制台反代用的共享密钥


def require_admin(request: Request, sid: Optional[str] = Cookie(default=None, alias=COOKIE_NAME)) -> str:
    if SERVICE_KEY and hmac.compare_digest(request.headers.get("x-service-key", ""), SERVICE_KEY):
        return "console"
    if not check_session(sid):
        raise HTTPException(status_code=401, detail="未登录或登录已过期")
    return sid


# --------------------------------------------------------------------------- 模型
class LoginIn(BaseModel):
    password: str


class AnnouncementIn(BaseModel):
    title: str = Field(min_length=1, max_length=120)
    summary: str = ""
    content: str = ""
    published: bool = True
    pinned: bool = False


class StartModuleIn(BaseModel):
    title: str = Field(min_length=1, max_length=80)
    description: str = Field(default="", max_length=400)
    badge: int = Field(default=0, ge=0, le=999999)
    online: bool = True
    sort_order: int = Field(default=0, ge=0, le=99999)
    published: bool = True


class ConfigIn(BaseModel):
    items: dict[str, str]


class FeedbackIn(BaseModel):
    device_id: str = ""
    app_version: str = ""
    category: str = "其他"
    contact: str = ""
    content: str = Field(min_length=1, max_length=4000)


class FeedbackPatch(BaseModel):
    status: Optional[str] = None
    reply: Optional[str] = None


app = FastAPI(title="小雨电竞 后端", version="0.1.0", docs_url="/api/docs", redoc_url=None)
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
    allow_credentials=False,
)


@app.on_event("startup")
def _startup() -> None:
    init_db()


# --------------------------------------------------------------------------- 公开接口
@app.get("/api/v1/health")
def health() -> dict[str, Any]:
    return {"ok": True, "service": "xiaoyu-esports-backend", "time": now_iso()}


@app.get("/api/v1/announcements")
def public_announcements(limit: int = 20) -> dict[str, Any]:
    with db() as conn:
        rows = conn.execute(
            "SELECT id, title, summary, content, pinned, created_at FROM announcements"
            " WHERE published=1 ORDER BY pinned DESC, id DESC LIMIT ?",
            (max(1, min(limit, 100)),),
        ).fetchall()
    return {"items": [dict(r) for r in rows]}


@app.get("/api/v1/announcement/latest")
def public_latest_announcement() -> dict[str, Any]:
    with db() as conn:
        row = conn.execute(
            "SELECT id, title, summary, content, pinned, created_at FROM announcements"
            " WHERE published=1 ORDER BY pinned DESC, id DESC LIMIT 1"
        ).fetchone()
    if row is None:
        raise HTTPException(status_code=404, detail="暂无公告")
    return dict(row)


def _so_file_of(row: sqlite3.Row) -> Optional[Path]:
    stored = (row["so_stored"] if "so_stored" in row.keys() else "") or ""
    if not stored:
        return None
    path = SO_DIR / stored
    return path if path.is_file() else None


def _apk_file_of(row: sqlite3.Row) -> Optional[Path]:
    stored = (row["apk_stored"] if "apk_stored" in row.keys() else "") or ""
    if not stored:
        return None
    path = APK_DIR / stored
    return path if path.is_file() else None


def _start_module_public(row: sqlite3.Row) -> dict[str, Any]:
    so_path = _so_file_of(row)
    apk_path = _apk_file_of(row)
    so_name = (row["so_name"] if "so_name" in row.keys() else "") or ""
    mid = int(row["id"])
    return {
        "id": mid,
        "title": row["title"],
        "description": row["description"],
        "badge": int(row["badge"] or 0),
        "online": bool(row["online"]),
        "has_so": so_path is not None,
        "so_name": so_name if so_path is not None else "",
        "so_url": f"/api/v1/start/modules/{mid}/so" if so_path is not None else "",
        "so_size": so_path.stat().st_size if so_path is not None else 0,
        "has_apk": apk_path is not None,
        "apk_url": f"/api/v1/start/modules/{mid}/apk" if apk_path is not None else "",
        "apk_size": apk_path.stat().st_size if apk_path is not None else 0,
        "module_pkg": MODULE_PACKAGE if apk_path is not None else "",
    }


@app.get("/api/v1/start/modules")
def public_start_modules() -> dict[str, Any]:
    """App Start 页：已发布的脚本/驱动模块列表。"""
    with db() as conn:
        rows = conn.execute(
            "SELECT id, title, description, badge, online, so_name, so_stored, apk_stored"
            " FROM start_modules WHERE published=1 ORDER BY sort_order ASC, id ASC"
        ).fetchall()
    return {"items": [_start_module_public(r) for r in rows]}


@app.get("/api/v1/start/modules/{item_id}/so")
def public_download_start_module_so(item_id: int) -> FileResponse:
    """App 下载模块对应的 .so（兼容旧客户端）。"""
    with db() as conn:
        row = conn.execute(
            "SELECT id, title, so_name, so_stored, published FROM start_modules WHERE id=?",
            (item_id,),
        ).fetchone()
    if row is None or not row["published"]:
        raise HTTPException(status_code=404, detail="模块不存在或未发布")
    path = _so_file_of(row)
    if path is None:
        raise HTTPException(status_code=404, detail="这个模块还没上传 SO")
    download_name = (row["so_name"] or path.name).strip() or f"module_{item_id}.so"
    if not download_name.lower().endswith(".so"):
        download_name += ".so"
    return FileResponse(
        path,
        media_type="application/octet-stream",
        filename=download_name,
    )


@app.get("/api/v1/start/modules/{item_id}/apk")
def public_download_start_module_apk(item_id: int) -> FileResponse:
    """App 下载可安装的模块 APK（无 Root：安装后 SO 在 nativeLibraryDir）。"""
    with db() as conn:
        row = conn.execute(
            "SELECT id, title, so_name, apk_stored, published FROM start_modules WHERE id=?",
            (item_id,),
        ).fetchone()
    if row is None or not row["published"]:
        raise HTTPException(status_code=404, detail="模块不存在或未发布")
    path = _apk_file_of(row)
    if path is None:
        raise HTTPException(status_code=404, detail="这个模块还没生成安装包，请后台重新上传 SO")
    so_name = (row["so_name"] or "module").rsplit(".", 1)[0]
    filename = f"211mod_{item_id}_{so_name}.apk"
    return FileResponse(
        path,
        media_type="application/vnd.android.package-archive",
        filename=filename,
    )


@app.get("/api/v1/config")
def public_config() -> dict[str, str]:
    with db() as conn:
        rows = conn.execute("SELECT k, v FROM app_config").fetchall()
    return {r["k"]: r["v"] for r in rows}


@app.get("/api/v1/version")
def public_version() -> dict[str, Any]:
    """App 启动时拉一次：version_code 大于本机版本就提示更新，force=1 时不可跳过。"""
    with db() as conn:
        rows = {r["k"]: r["v"] for r in conn.execute(
            "SELECT k, v FROM app_config WHERE k LIKE 'apk_%'"
        ).fetchall()}
    try:
        code = int(rows.get("apk_version_code") or 0)
    except ValueError:
        code = 0
    return {
        "ok": True,
        "version_code": code,
        "version_name": rows.get("apk_version_name") or "",
        "force": (rows.get("apk_force") or "0").strip() in ("1", "true", "yes"),
        "url": rows.get("apk_url") or "",
        "notes": rows.get("apk_notes") or "",
    }


@app.post("/api/v1/feedback")
def submit_feedback(payload: FeedbackIn) -> dict[str, Any]:
    t = now_iso()
    with db() as conn:
        cur = conn.execute(
            "INSERT INTO feedback(device_id, app_version, category, contact, content, status, created_at, updated_at)"
            " VALUES (?,?,?,?,?,'open',?,?)",
            (payload.device_id, payload.app_version, payload.category, payload.contact, payload.content, t, t),
        )
    return {"ok": True, "id": cur.lastrowid}


# --------------------------------------------------------------------------- 管理接口
@app.post("/api/admin/login")
def admin_login(payload: LoginIn, response: Response) -> dict[str, Any]:
    if not hmac.compare_digest(payload.password.strip(), ADMIN_PASSWORD):
        raise HTTPException(status_code=403, detail="密码不对")
    token, expires = issue_session()
    response.set_cookie(
        COOKIE_NAME,
        token,
        max_age=SESSION_DAYS * 86400,
        httponly=True,
        samesite="lax",
        path="/",
    )
    return {"ok": True, "expires_at": expires}


@app.post("/api/admin/logout")
def admin_logout(response: Response, sid: Optional[str] = Cookie(default=None, alias=COOKIE_NAME)) -> dict[str, Any]:
    if sid:
        with db() as conn:
            conn.execute("DELETE FROM sessions WHERE token=?", (sid,))
    response.delete_cookie(COOKIE_NAME, path="/")
    return {"ok": True}


@app.get("/api/admin/me")
def admin_me(_: str = Depends(require_admin)) -> dict[str, Any]:
    return {"ok": True}


@app.get("/api/admin/stats")
def admin_stats(_: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        ann = conn.execute("SELECT COUNT(*) c FROM announcements").fetchone()["c"]
        fb_open = conn.execute("SELECT COUNT(*) c FROM feedback WHERE status='open'").fetchone()["c"]
        fb_all = conn.execute("SELECT COUNT(*) c FROM feedback").fetchone()["c"]
        threads = conn.execute("SELECT COUNT(*) c FROM service_threads").fetchone()["c"]
        unread = conn.execute("SELECT COALESCE(SUM(unread_agent),0) c FROM service_threads").fetchone()["c"]
        users = conn.execute("SELECT COUNT(*) c FROM users").fetchone()["c"]
        modules = conn.execute("SELECT COUNT(*) c FROM start_modules").fetchone()["c"]
        recent = conn.execute(
            "SELECT id, category, content, status, created_at FROM feedback ORDER BY id DESC LIMIT 5"
        ).fetchall()
    return {
        "announcements": ann,
        "feedback_open": fb_open,
        "feedback_total": fb_all,
        "chat_threads": threads,
        "chat_unread": unread,
        "users": users,
        "start_modules": modules,
        "recent_feedback": [dict(r) for r in recent],
    }


@app.get("/api/admin/announcements")
def admin_list_announcements(_: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        rows = conn.execute("SELECT * FROM announcements ORDER BY pinned DESC, id DESC").fetchall()
    return {"items": [dict(r) for r in rows]}


@app.post("/api/admin/announcements")
def admin_create_announcement(payload: AnnouncementIn, _: str = Depends(require_admin)) -> dict[str, Any]:
    t = now_iso()
    with db() as conn:
        cur = conn.execute(
            "INSERT INTO announcements(title, summary, content, published, pinned, created_at, updated_at)"
            " VALUES (?,?,?,?,?,?,?)",
            (payload.title, payload.summary, payload.content, int(payload.published), int(payload.pinned), t, t),
        )
    return {"ok": True, "id": cur.lastrowid}


@app.put("/api/admin/announcements/{item_id}")
def admin_update_announcement(
    item_id: int, payload: AnnouncementIn, _: str = Depends(require_admin)
) -> dict[str, Any]:
    with db() as conn:
        cur = conn.execute(
            "UPDATE announcements SET title=?, summary=?, content=?, published=?, pinned=?, updated_at=?"
            " WHERE id=?",
            (
                payload.title,
                payload.summary,
                payload.content,
                int(payload.published),
                int(payload.pinned),
                now_iso(),
                item_id,
            ),
        )
    if cur.rowcount == 0:
        raise HTTPException(status_code=404, detail="公告不存在")
    return {"ok": True}


@app.delete("/api/admin/announcements/{item_id}")
def admin_delete_announcement(item_id: int, _: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        conn.execute("DELETE FROM announcements WHERE id=?", (item_id,))
    return {"ok": True}


def _safe_so_display_name(raw: str, fallback: str = "module.so") -> str:
    name = Path((raw or "").strip()).name
    name = re.sub(r"[^\w.\-\u4e00-\u9fff]+", "_", name).strip("._")
    if not name:
        name = fallback
    if not name.lower().endswith(".so"):
        name += ".so"
    return name[:120]


def _admin_module_item(row: sqlite3.Row) -> dict[str, Any]:
    item = dict(row)
    path = _so_file_of(row)
    item["has_so"] = path is not None
    item["so_size"] = path.stat().st_size if path is not None else 0
    return item


@app.get("/api/admin/start/modules")
def admin_list_start_modules(_: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        rows = conn.execute(
            "SELECT * FROM start_modules ORDER BY sort_order ASC, id ASC"
        ).fetchall()
    return {"items": [_admin_module_item(r) for r in rows]}


@app.post("/api/admin/start/modules")
def admin_create_start_module(payload: StartModuleIn, _: str = Depends(require_admin)) -> dict[str, Any]:
    t = now_iso()
    with db() as conn:
        cur = conn.execute(
            "INSERT INTO start_modules(title, description, badge, online, sort_order, published, created_at, updated_at)"
            " VALUES (?,?,?,?,?,?,?,?)",
            (
                payload.title.strip(),
                payload.description.strip(),
                int(payload.badge),
                int(payload.online),
                int(payload.sort_order),
                int(payload.published),
                t,
                t,
            ),
        )
    return {"ok": True, "id": cur.lastrowid}


@app.put("/api/admin/start/modules/{item_id}")
def admin_update_start_module(
    item_id: int, payload: StartModuleIn, _: str = Depends(require_admin)
) -> dict[str, Any]:
    with db() as conn:
        cur = conn.execute(
            "UPDATE start_modules SET title=?, description=?, badge=?, online=?, sort_order=?, published=?, updated_at=?"
            " WHERE id=?",
            (
                payload.title.strip(),
                payload.description.strip(),
                int(payload.badge),
                int(payload.online),
                int(payload.sort_order),
                int(payload.published),
                now_iso(),
                item_id,
            ),
        )
    if cur.rowcount == 0:
        raise HTTPException(status_code=404, detail="模块不存在")
    return {"ok": True}


def _collect_all_module_sos(conn: sqlite3.Connection) -> list[tuple[Path, str]]:
    """所有已上传 SO：(路径, 包内文件名)。同名后者覆盖。"""
    rows = conn.execute(
        "SELECT id, so_name, so_stored FROM start_modules"
        " WHERE so_stored IS NOT NULL AND so_stored != ''"
        " ORDER BY id ASC"
    ).fetchall()
    out: list[tuple[Path, str]] = []
    for r in rows:
        path = _so_file_of(r)
        if path is None:
            continue
        name = (r["so_name"] or path.name).strip() or path.name
        out.append((path, name))
    return out


def _rebuild_shared_module_apk(conn: sqlite3.Connection) -> tuple[str, Path]:
    """
    把库里全部 SO 打进同一个模块 APK，并写回所有模块的 apk_stored。
    解决：包名都是 com.debuggc.module，分开发只会互相覆盖、只能看见一个 SO。
    """
    from module_apk import build_module_apk_many

    so_files = _collect_all_module_sos(conn)
    if not so_files:
        raise HTTPException(status_code=400, detail="没有可打包的 SO")
    APK_DIR.mkdir(parents=True, exist_ok=True)
    apk_stored = f"all_{secrets.token_hex(8)}.apk"
    apk_dest = APK_DIR / apk_stored
    build_module_apk_many(so_files, apk_dest)
    old_apks = {
        (r["apk_stored"] or "")
        for r in conn.execute("SELECT apk_stored FROM start_modules").fetchall()
        if (r["apk_stored"] or "")
    }
    conn.execute(
        "UPDATE start_modules SET apk_stored=?, updated_at=? WHERE so_stored IS NOT NULL AND so_stored != ''",
        (apk_stored, now_iso()),
    )
    for name in old_apks:
        if name and name != apk_stored:
            p = APK_DIR / name
            if p.is_file():
                try:
                    p.unlink()
                except OSError:
                    pass
    return apk_stored, apk_dest


@app.post("/api/admin/start/modules/{item_id}/so")
async def admin_upload_start_module_so(
    item_id: int,
    file: UploadFile = File(...),
    _: str = Depends(require_admin),
) -> dict[str, Any]:
    """后台上传 .so，并重建「含全部 SO」的共享模块 APK（无 Root 注入）。"""
    SO_DIR.mkdir(parents=True, exist_ok=True)
    APK_DIR.mkdir(parents=True, exist_ok=True)
    with db() as conn:
        row = conn.execute("SELECT * FROM start_modules WHERE id=?", (item_id,)).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="模块不存在")
        display = _safe_so_display_name(file.filename or "", fallback=f"{row['title'] or 'module'}.so")
        stored = f"{item_id}_{secrets.token_hex(8)}.so"
        dest = SO_DIR / stored
        old = _so_file_of(row)
        raw = await file.read()
        if not raw:
            raise HTTPException(status_code=400, detail="空文件")
        if len(raw) > 80 * 1024 * 1024:
            raise HTTPException(status_code=400, detail="SO 太大了（上限 80MB）")
        dest.write_bytes(raw)

        conn.execute(
            "UPDATE start_modules SET so_name=?, so_stored=?, updated_at=? WHERE id=?",
            (display, stored, now_iso(), item_id),
        )
        try:
            apk_stored, apk_dest = _rebuild_shared_module_apk(conn)
        except HTTPException:
            raise
        except Exception as e:
            try:
                dest.unlink()
            except OSError:
                pass
            raise HTTPException(status_code=500, detail=f"生成模块 APK 失败：{e}") from e

    if old is not None and old.exists() and old != dest:
        try:
            old.unlink()
        except OSError:
            pass
    with db() as conn:
        so_n = len(_collect_all_module_sos(conn))
    return {
        "ok": True,
        "so_name": display,
        "so_size": len(raw),
        "apk_size": apk_dest.stat().st_size,
        "apk_so_count": so_n,
        "module_pkg": MODULE_PACKAGE,
        "hint": "模块包内含全部已上传 SO，安装一次即可切换使用",
    }


@app.delete("/api/admin/start/modules/{item_id}")
def admin_delete_start_module(item_id: int, _: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        row = conn.execute("SELECT * FROM start_modules WHERE id=?", (item_id,)).fetchone()
        if row is not None:
            for path in (_so_file_of(row), _apk_file_of(row)):
                if path is not None:
                    try:
                        path.unlink()
                    except OSError:
                        pass
        conn.execute("DELETE FROM start_modules WHERE id=?", (item_id,))
    return {"ok": True}


@app.get("/api/admin/config")
def admin_get_config(_: str = Depends(require_admin)) -> dict[str, str]:
    with db() as conn:
        rows = conn.execute("SELECT k, v FROM app_config").fetchall()
    return {r["k"]: r["v"] for r in rows}


@app.put("/api/admin/config")
def admin_set_config(payload: ConfigIn, _: str = Depends(require_admin)) -> dict[str, Any]:
    t = now_iso()
    with db() as conn:
        for k, v in payload.items.items():
            conn.execute(
                "INSERT INTO app_config(k, v, updated_at) VALUES (?,?,?)"
                " ON CONFLICT(k) DO UPDATE SET v=excluded.v, updated_at=excluded.updated_at",
                (k, str(v), t),
            )
    return {"ok": True}


@app.get("/api/admin/feedback")
def admin_feedback(status: Optional[str] = None, _: str = Depends(require_admin)) -> dict[str, Any]:
    q = "SELECT * FROM feedback"
    args: list[Any] = []
    if status:
        q += " WHERE status=?"
        args.append(status)
    q += " ORDER BY id DESC LIMIT 300"
    with db() as conn:
        rows = conn.execute(q, args).fetchall()
    return {"items": [dict(r) for r in rows]}


@app.patch("/api/admin/feedback/{item_id}")
def admin_patch_feedback(item_id: int, payload: FeedbackPatch, _: str = Depends(require_admin)) -> dict[str, Any]:
    fields, args = [], []
    if payload.status is not None:
        fields.append("status=?")
        args.append(payload.status)
    if payload.reply is not None:
        fields.append("reply=?")
        args.append(payload.reply)
    if not fields:
        return {"ok": True}
    fields.append("updated_at=?")
    args.append(now_iso())
    args.append(item_id)
    with db() as conn:
        conn.execute(f"UPDATE feedback SET {', '.join(fields)} WHERE id=?", args)
    return {"ok": True}


# --------------------------------------------------------------------------- 管理面板
# 旧 admin.html 已下线，管理统一走 :8081 控制台
CONSOLE_URL = os.environ.get("CONSOLE_URL", "http://189.105.81.196:8081/")


@app.get("/admin", include_in_schema=False)
@app.get("/", include_in_schema=False)
def admin_page() -> RedirectResponse:
    return RedirectResponse(CONSOLE_URL, status_code=302)


@app.get("/favicon.ico", include_in_schema=False)
def favicon() -> Response:
    return Response(status_code=204)


# ============================ 账号 & 开黑动态流 ============================
QQ_DOMAIN = "@qq.com"


def _hash_pwd(password: str, salt: Optional[str] = None) -> str:
    salt = salt or secrets.token_hex(8)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode(), salt.encode(), 120_000).hex()
    return f"pbkdf2${salt}${digest}"


def _verify_pwd(password: str, stored: str) -> bool:
    try:
        _, salt, _ = stored.split("$", 2)
    except ValueError:
        return False
    return hmac.compare_digest(_hash_pwd(password, salt), stored)


def _token_of(authorization: Optional[str]) -> str:
    if not authorization:
        return ""
    parts = authorization.split(None, 1)
    if len(parts) == 2 and parts[0].lower() == "bearer":
        return parts[1].strip()
    return authorization.strip()


def _user_by_token(token: str) -> Optional[sqlite3.Row]:
    if not token:
        return None
    with db() as conn:
        row = conn.execute(
            "SELECT u.* FROM user_tokens t JOIN users u ON u.id = t.user_id WHERE t.token = ?",
            (token,),
        ).fetchone()
        if row is not None:
            conn.execute("UPDATE users SET last_seen = ? WHERE id = ?", (now_iso(), row["id"]))
    return row


def require_user(authorization: Optional[str] = Header(default=None)) -> sqlite3.Row:
    row = _user_by_token(_token_of(authorization))
    if row is None:
        raise HTTPException(status_code=401, detail="请先登录")
    return row


class SendCodeIn(BaseModel):
    email: str = Field(min_length=5, max_length=64)
    purpose: str = Field(default="register", max_length=16)


class RegisterIn(BaseModel):
    email: str = Field(min_length=5, max_length=64)
    password: str = Field(min_length=6, max_length=64)
    nick: str = Field(default="", max_length=16)
    code: str = Field(default="", max_length=8)


class LoginIn2(BaseModel):
    email: str = Field(min_length=5, max_length=64)
    password: str = Field(min_length=1, max_length=64)


def _nick_or_default(email: str, nick: str) -> str:
    nick = (nick or "").strip()
    if nick:
        return nick[:16]
    return email.split("@")[0][:16]


def _qq_of(email: str) -> str:
    prefix = (email or "").split("@")[0]
    return prefix if prefix.isdigit() else ""


def _public_user(row: sqlite3.Row) -> dict[str, Any]:
    email = row["email"]
    qq = _qq_of(email)
    return {
        "id": row["id"],
        "email": email,
        "nick": row["nick"] or _nick_or_default(email, ""),
        "qq": qq,
        "avatar": f"https://q1.qlogo.cn/g?b=sdk&nk={qq}&s=640" if qq else "",
    }


def _get_setting(key: str, default: str = "") -> str:
    with db() as conn:
        row = conn.execute("SELECT value FROM settings WHERE key = ?", (key,)).fetchone()
    return row["value"] if row else default


def _set_setting(key: str, value: str) -> None:
    with db() as conn:
        conn.execute(
            "INSERT INTO settings(key, value) VALUES(?, ?) "
            "ON CONFLICT(key) DO UPDATE SET value = excluded.value",
            (key, value),
        )


def _smtp_creds() -> tuple[str, str, str, int]:
    """环境变量优先，其次后台面板里配的。"""
    user = SMTP_USER or _get_setting("smtp_user")
    pwd = SMTP_PASS or _get_setting("smtp_pass")
    host = SMTP_HOST or _get_setting("smtp_host", "smtp.qq.com")
    try:
        port = int(_get_setting("smtp_port", str(SMTP_PORT)) or SMTP_PORT)
    except ValueError:
        port = SMTP_PORT
    return user, pwd, host, port


def _send_mail(to_email: str, code: str) -> bool:
    """用 QQ 邮箱 SMTP 发验证码；没配账号就返回 False，让前端显示测试码。"""
    global LAST_MAIL_ERROR
    mail_user, mail_pass, mail_host, mail_port = _smtp_creds()
    if not mail_user or not mail_pass:
        LAST_MAIL_ERROR = "未配置发件邮箱或授权码"
        return False
    try:
        import smtplib
        from email.mime.text import MIMEText
        from email.header import Header

        msg = MIMEText(
            f"你的 小雨电竞验证码：\n\n        【 {code} 】\n\n10 分钟内有效。\n如果不是你本人操作，请忽略这封邮件。\n\n—— 小雨电竞",
            "plain",
            "utf-8",
        )
        msg["Subject"] = Header("小雨电竞 · 注册验证码", "utf-8")
        from email.utils import formataddr
        msg["From"] = formataddr(("小雨电竞", mail_user), "utf-8")
        msg["To"] = to_email
        with smtplib.SMTP_SSL(mail_host, mail_port, timeout=12) as s:
            s.login(mail_user, mail_pass)
            s.sendmail(mail_user, [to_email], msg.as_string())
        LAST_MAIL_ERROR = ""
        return True
    except Exception as exc:
        LAST_MAIL_ERROR = f"{type(exc).__name__}: {exc}"
        print("[mail] send failed ->", LAST_MAIL_ERROR, flush=True)
        return False


class ResetPasswordIn(BaseModel):
    email: str = Field(min_length=5, max_length=64)
    password: str = Field(min_length=6, max_length=64)
    code: str = Field(min_length=4, max_length=8)


@app.post("/api/v1/auth/send_code")
def auth_send_code(payload: SendCodeIn) -> dict[str, Any]:
    """purpose=register：未注册才发；purpose=reset：已注册才发（找回账号）。"""
    email = payload.email.strip().lower()
    if not email.endswith(QQ_DOMAIN):
        raise HTTPException(status_code=400, detail="请填写 QQ 邮箱（xxx@qq.com）")
    prefix = email.split("@")[0]
    if not prefix.isdigit() or not (5 <= len(prefix) <= 12):
        raise HTTPException(status_code=400, detail="QQ 邮箱前缀要是 QQ 号，例如 123456@qq.com")
    purpose = (payload.purpose or "register").strip().lower()
    if purpose not in ("register", "reset"):
        purpose = "register"
    now = int(time.time())
    with db() as conn:
        row = conn.execute("SELECT sent_at FROM email_codes WHERE email = ?", (email,)).fetchone()
        if row is not None and now - int(row["sent_at"]) < 55:
            raise HTTPException(status_code=429, detail="刚发过啦，60 秒后再试")
        registered = conn.execute("SELECT id FROM users WHERE email = ?", (email,)).fetchone()
        if purpose == "register" and registered is not None:
            raise HTTPException(status_code=409, detail="这个邮箱已经注册过了，直接登录吧")
        if purpose == "reset" and registered is None:
            raise HTTPException(status_code=404, detail="这个邮箱还没注册，请先去注册")
        code = f"{secrets.randbelow(1_000_000):06d}"
        conn.execute(
            "INSERT OR REPLACE INTO email_codes (email, code, expires_at, sent_at) VALUES (?,?,?,?)",
            (email, code, now + 600, now),
        )
    delivered = _send_mail(email, code)
    body: dict[str, Any] = {"ok": True, "sent": delivered, "avatar": f"https://q1.qlogo.cn/g?b=sdk&nk={prefix}&s=640"}
    if not delivered:
        # 没配 SMTP 时把验证码回给 App，前端会显示「测试验证码」
        body["dev_code"] = code
    return body


@app.post("/api/v1/auth/reset_password")
def auth_reset_password(payload: ResetPasswordIn) -> dict[str, Any]:
    email = payload.email.strip().lower()
    if not email.endswith(QQ_DOMAIN):
        raise HTTPException(status_code=400, detail="请填写 QQ 邮箱（xxx@qq.com）")
    pwd = payload.password.strip()
    if len(pwd) < 6:
        raise HTTPException(status_code=400, detail="密码至少 6 位")
    code = (payload.code or "").strip()
    now = int(time.time())
    with db() as conn:
        user = conn.execute("SELECT id FROM users WHERE email = ?", (email,)).fetchone()
        if user is None:
            raise HTTPException(status_code=404, detail="这个邮箱还没注册")
        row = conn.execute("SELECT code, expires_at FROM email_codes WHERE email = ?", (email,)).fetchone()
        if row is None:
            raise HTTPException(status_code=400, detail="先点「获取验证码」")
        if int(row["expires_at"]) < now:
            raise HTTPException(status_code=400, detail="验证码过期了，重新获取")
        if code != row["code"]:
            raise HTTPException(status_code=400, detail="验证码不对")
        conn.execute(
            "UPDATE users SET pwd_hash = ? WHERE email = ?",
            (_hash_pwd(pwd), email),
        )
        conn.execute("DELETE FROM email_codes WHERE email = ?", (email,))
        # 旧 token 全部失效，强制重新登录
        conn.execute("DELETE FROM user_tokens WHERE user_id = ?", (int(user["id"]),))
    return {"ok": True, "message": "密码已重置，请用新密码登录"}


@app.post("/api/v1/auth/register")
def auth_register(payload: RegisterIn) -> dict[str, Any]:
    email = payload.email.strip().lower()
    if not email.endswith(QQ_DOMAIN):
        raise HTTPException(status_code=400, detail="请填写 QQ 邮箱（xxx@qq.com）")
    pwd = payload.password.strip()
    if len(pwd) < 6:
        raise HTTPException(status_code=400, detail="密码至少 6 位")
    code = (payload.code or "").strip()
    now = int(time.time())
    with db() as conn:
        row = conn.execute("SELECT code, expires_at FROM email_codes WHERE email = ?", (email,)).fetchone()
    if row is None:
        raise HTTPException(status_code=400, detail="先点「获取验证码」")
    if int(row["expires_at"]) < now:
        raise HTTPException(status_code=400, detail="验证码过期了，重新获取")
    if code != row["code"]:
        raise HTTPException(status_code=400, detail="验证码不对")
    stamp = now_iso()
    with db() as conn:
        exists = conn.execute("SELECT id FROM users WHERE email = ?", (email,)).fetchone()
        if exists is not None:
            raise HTTPException(status_code=409, detail="这个邮箱已经注册过了，直接登录吧")
        cur = conn.execute(
            "INSERT INTO users (email, nick, pwd_hash, last_seen, created_at) VALUES (?,?,?,?,?)",
            (email, _nick_or_default(email, payload.nick), _hash_pwd(pwd), stamp, stamp),
        )
        uid = int(cur.lastrowid)
        token = secrets.token_urlsafe(24)
        conn.execute("INSERT INTO user_tokens (token, user_id, created_at) VALUES (?,?,?)", (token, uid, stamp))
        conn.execute("DELETE FROM email_codes WHERE email = ?", (email,))
        user = conn.execute("SELECT * FROM users WHERE id = ?", (uid,)).fetchone()
    return {"ok": True, "token": token, "user": _public_user(user)}


@app.post("/api/v1/auth/login")
def auth_login(payload: LoginIn2) -> dict[str, Any]:
    email = payload.email.strip().lower()
    with db() as conn:
        row = conn.execute("SELECT * FROM users WHERE email = ?", (email,)).fetchone()
        if row is None or not _verify_pwd(payload.password.strip(), row["pwd_hash"]):
            raise HTTPException(status_code=401, detail="邮箱或密码不对")
        token = secrets.token_urlsafe(24)
        conn.execute(
            "INSERT INTO user_tokens (token, user_id, created_at) VALUES (?,?,?)",
            (token, row["id"], now_iso()),
        )
    return {"ok": True, "token": token, "user": _public_user(row)}


@app.get("/api/v1/auth/me")
def auth_me(user: sqlite3.Row = Depends(require_user)) -> dict[str, Any]:
    return {"ok": True, "user": _public_user(user)}


@app.get("/api/admin/smtp")
def admin_get_smtp(_: str = Depends(require_admin)) -> dict[str, Any]:
    user, pwd, host, port = _smtp_creds()
    return {"ok": True, "user": user, "host": host, "port": port, "configured": bool(user and pwd)}


@app.post("/api/admin/smtp")
def admin_set_smtp(payload: dict[str, Any], _: str = Depends(require_admin)) -> dict[str, Any]:
    user = str(payload.get("user", "")).strip()
    pwd = str(payload.get("pass", "")).strip()
    host = str(payload.get("host", "smtp.qq.com")).strip() or "smtp.qq.com"
    try:
        port = int(payload.get("port", 465))
    except (TypeError, ValueError):
        port = 465
    _set_setting("smtp_user", user)
    _set_setting("smtp_host", host)
    _set_setting("smtp_port", str(port))
    if pwd:
        _set_setting("smtp_pass", pwd)
    return {"ok": True, "configured": bool(user and (pwd or _get_setting("smtp_pass")))}


@app.post("/api/admin/smtp/test")
def admin_test_smtp(payload: dict[str, Any], _: str = Depends(require_admin)) -> dict[str, Any]:
    to_email = str(payload.get("to", "")).strip().lower()
    if not to_email:
        raise HTTPException(status_code=400, detail="填一个收件邮箱")
    ok = _send_mail(to_email, "888888")
    if ok:
        return {"ok": True, "sent": True, "detail": "已发送"}
    return {"ok": False, "sent": False, "detail": f"发送失败：{LAST_MAIL_ERROR or '未知原因'}"}


# 抽奖 / 兑换、客服模块（放在最后导入，避免和 app 的 db/auth 工具循环依赖）
from lottery_api import router as _lottery_router  # noqa: E402
from service_api import router as _service_router  # noqa: E402

app.include_router(_lottery_router)
app.include_router(_service_router)
