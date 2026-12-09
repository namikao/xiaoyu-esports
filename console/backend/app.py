#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
小雨电竞 · 运营控制台后端 (FastAPI + SQLite + RainYun 对象存储)
------------------------------------------------------------
- 外观配置（开机 Logo / 默认背景）自己管，图片传对象存储
- 其余后台接口（公告/模块/反馈/聊天/配置/发信）反代到 127.0.0.1:8080
- 前端 Vue 构建产物放 ./static

环境变量见 .env.example
"""
from __future__ import annotations

import hashlib
import hmac
import json
import secrets
import os
import re
import sqlite3
import time
from datetime import datetime, timezone, timedelta
from pathlib import Path
from typing import Any, Optional

import boto3
import httpx
from botocore.config import Config as BotoConfig
from fastapi import Cookie, Depends, FastAPI, File, HTTPException, Request, Response, UploadFile
from fastapi.responses import FileResponse, JSONResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field

BASE_DIR = Path(__file__).resolve().parent


def _load_env() -> None:
    env_file = BASE_DIR / ".env"
    if not env_file.is_file():
        return
    for line in env_file.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        os.environ.setdefault(k.strip(), v.strip().strip('"').strip("'"))


_load_env()

DB_PATH = Path(os.environ.get("DB_PATH", BASE_DIR / "data" / "console.db"))
STATIC_DIR = Path(os.environ.get("STATIC_DIR", BASE_DIR / "static"))
UPSTREAM = os.environ.get("UPSTREAM", "http://127.0.0.1:8080").rstrip("/")

S3_ENDPOINT = os.environ.get("S3_ENDPOINT", "https://cn-nb2.rains3.com")
S3_BUCKET = os.environ.get("S3_BUCKET", "11123")
S3_REGION = os.environ.get("S3_REGION", "cn-nb2")
S3_KEY = os.environ.get("S3_KEY", "")
S3_SECRET = os.environ.get("S3_SECRET", "")
S3_PREFIX = os.environ.get("S3_PREFIX", "xiaoyu/media").strip("/")
PUBLIC_BASE = os.environ.get("PUBLIC_BASE", f"https://{S3_BUCKET}.{S3_REGION}.rains3.com").rstrip("/")

COOKIE_NAME = "sid"
CN_TZ = timezone(timedelta(hours=8))
MAX_IMAGE = 8 * 1024 * 1024
IMAGE_TYPES = {"image/png": "png", "image/jpeg": "jpg", "image/webp": "webp"}
MAX_APK = 300 * 1024 * 1024

APPS = ("xiaoyu",)
SLOTS = {
    "boot.logo_url": "开机 Logo",
    "bg.portrait_url": "默认背景（竖屏）",
    "bg.tablet_url": "默认背景（横屏/平板）",
    "chat.bg_url": "聊天背景",
    "game.wheel_bg_url": "转盘背景",
    "game.scratch_bg_url": "刮刮乐背景",
    "game.box_bg_url": "盲盒背景",
}


def now_iso() -> str:
    return datetime.now(CN_TZ).strftime("%Y-%m-%d %H:%M:%S")


def db() -> sqlite3.Connection:
    DB_PATH.parent.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    return conn


def init_db() -> None:
    with db() as conn:
        conn.execute(
            "CREATE TABLE IF NOT EXISTS media("
            " id INTEGER PRIMARY KEY AUTOINCREMENT,"
            " skey TEXT UNIQUE, name TEXT, mime TEXT, size INTEGER, created_at TEXT)"
        )
        conn.execute(
            "CREATE TABLE IF NOT EXISTS appearance("
            " app TEXT PRIMARY KEY, data TEXT, ver INTEGER DEFAULT 0, updated_at TEXT)"
        )


app = FastAPI(title="小雨电竞 控制台", version="0.1.0", docs_url=None, redoc_url=None)


@app.on_event("startup")
def _startup() -> None:
    init_db()


# ------------------------------------------------------------------ 工具
_s3 = None


def s3_client():
    global _s3
    if _s3 is None:
        _s3 = boto3.client(
            "s3",
            endpoint_url=S3_ENDPOINT,
            aws_access_key_id=S3_KEY,
            aws_secret_access_key=S3_SECRET,
            region_name=S3_REGION,
            config=BotoConfig(
                signature_version="s3v4",
                s3={"addressing_style": "virtual"},
                retries={"max_attempts": 3, "mode": "standard"},
                connect_timeout=8,
                read_timeout=60,
            ),
        )
    return _s3


def object_url(skey: str) -> str:
    return f"{PUBLIC_BASE}/{skey}"


_cfg_cache: dict[str, Any] = {"t": 0.0, "data": {}}


def upstream_config() -> dict[str, str]:
    """8080 的 App 配置，给 shop_url / notice_tip 兜底；失败就空着。"""
    if time.time() - _cfg_cache["t"] < 30:
        return _cfg_cache["data"]
    try:
        with httpx.Client(timeout=3) as c:
            r = c.get(f"{UPSTREAM}/api/v1/config")
            data = r.json() if r.status_code == 200 else {}
    except Exception:
        data = {}
    _cfg_cache.update(t=time.time(), data=data if isinstance(data, dict) else {})
    return _cfg_cache["data"]


# ------------------------------------------------------------------ 登录（控制台独立账号）
CONSOLE_USER = os.environ.get("CONSOLE_USER", "xiaoyu")
CONSOLE_PASS = os.environ.get("CONSOLE_PASS", "")  # 必须由 .env 提供，仓库不留默认密码
SERVICE_KEY = os.environ.get("SERVICE_KEY", "")   # 反代给 8080 的共享密钥
SESSION_TTL = 7 * 24 * 3600
_sessions: dict[str, float] = {}


class LoginIn(BaseModel):
    username: str = ""
    password: str = ""


@app.post("/api/admin/login")
def console_login(payload: LoginIn, response: Response) -> dict[str, Any]:
    if not CONSOLE_PASS:
        raise HTTPException(status_code=500, detail="服务端未配置 CONSOLE_PASS")
    if payload.username.strip() != CONSOLE_USER or not hmac.compare_digest(payload.password, CONSOLE_PASS):
        raise HTTPException(status_code=401, detail="用户名或密码不对")
    sid = secrets.token_urlsafe(24)
    _sessions[sid] = time.time() + SESSION_TTL
    response.set_cookie(COOKIE_NAME, sid, httponly=True, samesite="lax", max_age=SESSION_TTL)
    return {"ok": True}


@app.post("/api/admin/logout")
def console_logout(response: Response, sid: Optional[str] = Cookie(default=None, alias=COOKIE_NAME)) -> dict[str, Any]:
    if sid:
        _sessions.pop(sid, None)
    response.delete_cookie(COOKIE_NAME)
    return {"ok": True}


def require_admin(sid: Optional[str] = Cookie(default=None, alias=COOKIE_NAME)) -> str:
    if not sid or _sessions.get(sid, 0) <= time.time():
        raise HTTPException(status_code=401, detail="未登录或登录已过期")
    return sid


# ------------------------------------------------------------------ 模型
class BootIn(BaseModel):
    logo_url: str = ""
    logo_fit: str = "contain"
    duration_ms: int = Field(default=2600, ge=600, le=15000)
    show_text: bool = True


class BgIn(BaseModel):
    portrait_url: str = ""
    tablet_url: str = ""


class ChatIn(BaseModel):
    bg_url: str = ""


class GameIn(BaseModel):
    wheel_bg_url: str = ""
    scratch_bg_url: str = ""
    box_bg_url: str = ""
    box_theme: str = "glass"


class AppearanceIn(BaseModel):
    boot: BootIn = BootIn()
    bg: BgIn = BgIn()
    chat: ChatIn = ChatIn()
    game: GameIn = GameIn()
    shop_url: str = ""
    notice_tip: str = ""


def _app_of(app_name: str) -> str:
    return app_name if app_name in APPS else "xiaoyu"


def _url_ok(u: str) -> bool:
    return not u or u.startswith("http://") or u.startswith("https://")


def _appearance_defaults() -> dict[str, Any]:
    return AppearanceIn().model_dump()


def _read_appearance(app_name: str) -> dict[str, Any]:
    with db() as conn:
        row = conn.execute("SELECT data, ver, updated_at FROM appearance WHERE app=?", (app_name,)).fetchone()
    data = _appearance_defaults()
    ver, updated = 0, ""
    if row:
        try:
            saved = json.loads(row["data"])
        except Exception:
            saved = {}
        for k, v in saved.items():
            if isinstance(v, dict) and isinstance(data.get(k), dict):
                data[k].update(v)
            elif k in data:
                data[k] = v
        ver, updated = int(row["ver"] or 0), row["updated_at"] or ""
    data["app"], data["ver"], data["updated_at"] = app_name, ver, updated
    return data


# ------------------------------------------------------------------ 公开接口
@app.get("/api/v1/health")
def health() -> dict[str, Any]:
    up = False
    try:
        up = httpx.get(f"{UPSTREAM}/api/v1/health", timeout=2).status_code == 200
    except Exception:
        pass
    return {"ok": True, "upstream": up, "storage": bool(S3_KEY and S3_SECRET)}


@app.get("/api/v1/appearance")
def public_appearance(app_name: str = "xiaoyu") -> dict[str, Any]:
    name = _app_of(app_name)
    data = _read_appearance(name)
    cfg = upstream_config()
    if not data["shop_url"]:
        data["shop_url"] = cfg.get("shop_url", "")
    if not data["notice_tip"]:
        data["notice_tip"] = cfg.get("notice_tip", "")
    data.pop("app", None)
    data.pop("updated_at", None)
    return data


# ------------------------------------------------------------------ 外观管理
@app.get("/api/admin/appearance")
def admin_get_appearance(app_name: str = "xiaoyu", _: str = Depends(require_admin)) -> dict[str, Any]:
    return _read_appearance(_app_of(app_name))


@app.put("/api/admin/appearance")
def admin_set_appearance(
    payload: AppearanceIn, app_name: str = "xiaoyu", _: str = Depends(require_admin)
) -> dict[str, Any]:
    name = _app_of(app_name)
    urls = [
        payload.boot.logo_url,
        payload.bg.portrait_url,
        payload.bg.tablet_url,
        payload.chat.bg_url,
        payload.game.wheel_bg_url,
        payload.game.scratch_bg_url,
        payload.game.box_bg_url,
    ]
    if not all(_url_ok(u) for u in urls):
        raise HTTPException(status_code=400, detail="图片地址必须以 http(s):// 开头")
    if payload.boot.logo_fit not in ("contain", "cover"):
        raise HTTPException(status_code=400, detail="logo_fit 只能是 contain / cover")
    if payload.game.box_theme not in ("glass", "kraft"):
        raise HTTPException(status_code=400, detail="box_theme 只能是 glass / kraft")
    with db() as conn:
        row = conn.execute("SELECT ver FROM appearance WHERE app=?", (name,)).fetchone()
        ver = (int(row["ver"] or 0) if row else 0) + 1
        conn.execute(
            "INSERT INTO appearance(app, data, ver, updated_at) VALUES (?,?,?,?)"
            " ON CONFLICT(app) DO UPDATE SET data=excluded.data, ver=excluded.ver, updated_at=excluded.updated_at",
            (name, json.dumps(payload.model_dump(), ensure_ascii=False), ver, now_iso()),
        )
    return {"ok": True, "ver": ver}


# ------------------------------------------------------------------ 素材库
def _media_item(row: sqlite3.Row) -> dict[str, Any]:
    return {
        "id": row["id"],
        "url": object_url(row["skey"]),
        "name": row["name"],
        "mime": row["mime"],
        "size": row["size"],
        "created_at": row["created_at"],
    }


@app.get("/api/admin/media")
def admin_media(_: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        rows = conn.execute("SELECT * FROM media ORDER BY id DESC").fetchall()
        used: dict[str, list[str]] = {}
        for r in conn.execute("SELECT app, data FROM appearance").fetchall():
            for slot, label in SLOTS.items():
                grp, key = slot.split(".")
                try:
                    url = json.loads(r["data"]).get(grp, {}).get(key, "")
                except Exception:
                    url = ""
                if url:
                    used.setdefault(url, []).append(label)
    items = []
    for r in rows:
        item = _media_item(r)
        item["used_by"] = used.get(item["url"], [])
        items.append(item)
    return {"items": items}


@app.post("/api/admin/media")
def admin_upload_media(file: UploadFile = File(...), _: str = Depends(require_admin)) -> dict[str, Any]:
    mime = (file.content_type or "").lower()
    ext = IMAGE_TYPES.get(mime)
    if ext is None:
        raise HTTPException(status_code=400, detail="只支持 PNG / JPG / WEBP")
    data = file.file.read(MAX_IMAGE + 1)
    if len(data) > MAX_IMAGE:
        raise HTTPException(status_code=413, detail="图片太大了，8MB 以内")
    if not data:
        raise HTTPException(status_code=400, detail="空文件")
    if not S3_KEY or not S3_SECRET:
        raise HTTPException(status_code=500, detail="对象存储没配置")
    sha = hashlib.sha256(data).hexdigest()[:12]
    skey = f"{S3_PREFIX}/{sha}.{ext}"
    try:
        s3_client().put_object(
            Bucket=S3_BUCKET,
            Key=skey,
            Body=data,
            ContentType=mime,
            CacheControl="public, max-age=31536000, immutable",
        )
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"上传对象存储失败：{exc}")
    name = re.sub(r"[^\w.\-\u4e00-\u9fff]+", "_", Path(file.filename or "image").name)[:80] or f"{sha}.{ext}"
    with db() as conn:
        conn.execute(
            "INSERT INTO media(skey, name, mime, size, created_at) VALUES (?,?,?,?,?)"
            " ON CONFLICT(skey) DO UPDATE SET name=excluded.name",
            (skey, name, mime, len(data), now_iso()),
        )
        row = conn.execute("SELECT * FROM media WHERE skey=?", (skey,)).fetchone()
    return {"ok": True, "item": _media_item(row)}


@app.delete("/api/admin/media/{media_id}")
def admin_delete_media(media_id: int, _: str = Depends(require_admin)) -> dict[str, Any]:
    with db() as conn:
        row = conn.execute("SELECT * FROM media WHERE id=?", (media_id,)).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="图片不存在")
        url = object_url(row["skey"])
        used = []
        for r in conn.execute("SELECT data FROM appearance").fetchall():
            try:
                d = json.loads(r["data"])
            except Exception:
                d = {}
            for grp in ("boot", "bg", "chat", "game"):
                if url and url in [str(v) for v in (d.get(grp) or {}).values()]:
                    used.append(grp)
        if used:
            raise HTTPException(status_code=409, detail="这张图正被外观设置使用，先在「外观」里换掉")
        try:
            s3_client().delete_object(Bucket=S3_BUCKET, Key=row["skey"])
        except Exception:
            pass
        conn.execute("DELETE FROM media WHERE id=?", (media_id,))
    return {"ok": True}


# ------------------------------------------------------------------ App 更新包
@app.post("/api/admin/apk")
def admin_upload_apk(file: UploadFile = File(...), _: str = Depends(require_admin)) -> dict[str, Any]:
    if not (file.filename or "").lower().endswith(".apk"):
        raise HTTPException(status_code=400, detail="只支持 .apk")
    if not S3_KEY or not S3_SECRET:
        raise HTTPException(status_code=500, detail="对象存储没配置")
    data = file.file.read(MAX_APK + 1)
    if len(data) > MAX_APK:
        raise HTTPException(status_code=413, detail="APK 太大了，300MB 以内")
    if len(data) < 10_000:
        raise HTTPException(status_code=400, detail="文件太小，不像 APK")
    sha = hashlib.sha256(data).hexdigest()[:12]
    skey = f"xiaoyu/apk/xiaoyu-{sha}.apk"
    try:
        s3_client().put_object(
            Bucket=S3_BUCKET,
            Key=skey,
            Body=data,
            ContentType="application/vnd.android.package-archive",
            CacheControl="public, max-age=31536000, immutable",
        )
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"上传对象存储失败：{exc}")
    return {"ok": True, "url": object_url(skey), "size": len(data)}


# ------------------------------------------------------------------ 反代 8080
PROXY_HEADERS = ("content-type", "content-disposition", "cookie", "authorization", "accept")


@app.api_route("/api/admin/{path:path}", methods=["GET", "POST", "PUT", "PATCH", "DELETE"])
async def proxy_admin(path: str, request: Request, _: str = Depends(require_admin)) -> Response:
    body = await request.body()
    headers = {k: v for k, v in request.headers.items() if k.lower() in PROXY_HEADERS}
    if SERVICE_KEY:
        headers["x-service-key"] = SERVICE_KEY
    try:
        async with httpx.AsyncClient(timeout=180) as c:
            r = await c.request(
                request.method,
                f"{UPSTREAM}/api/admin/{path}",
                params=dict(request.query_params),
                content=body,
                headers=headers,
            )
    except Exception:
        raise HTTPException(status_code=503, detail="主服务暂时连不上，稍后再试")
    resp = Response(content=r.content, status_code=r.status_code)
    for k, v in r.headers.multi_items():
        if k.lower() in ("content-type", "set-cookie", "content-disposition", "cache-control", "etag"):
            resp.headers.append(k, v)
    return resp


# ------------------------------------------------------------------ 前端
if (STATIC_DIR / "assets").is_dir():
    app.mount("/assets", StaticFiles(directory=STATIC_DIR / "assets"), name="assets")


@app.get("/{full_path:path}", include_in_schema=False)
def spa(full_path: str):
    if full_path.startswith(("api/", "media/")):
        return JSONResponse({"detail": "Not Found"}, status_code=404)
    target = (STATIC_DIR / full_path).resolve()
    if full_path and target.is_file() and str(target).startswith(str(STATIC_DIR.resolve())):
        return FileResponse(target)
    index = STATIC_DIR / "index.html"
    if not index.is_file():
        return JSONResponse({"detail": "前端还没构建，先放构建产物到 static/"}, status_code=503)
    return FileResponse(index)
