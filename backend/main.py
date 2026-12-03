
import os
import secrets
import string
import sqlite3

from pathlib import Path
from contextlib import contextmanager
from datetime import datetime, timedelta, timezone
from hmac import compare_digest

from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field


app = FastAPI(title="SAFA TV Subscription API")

ADMIN_API_KEY = os.getenv("ADMIN_API_KEY", "").strip()
SQLITE_PATH = os.getenv("SQLITE_PATH", "safa_tv.db")


@contextmanager
def database():
    path = Path(SQLITE_PATH)
    path.parent.mkdir(parents=True, exist_ok=True)

    conn = sqlite3.connect(str(path), timeout=20)
    conn.row_factory = sqlite3.Row

    try:
        yield conn
        conn.commit()
    except Exception:
        conn.rollback()
        raise
    finally:
        conn.close()


def initialize_database():
    with database() as conn:
        conn.execute("""
            CREATE TABLE IF NOT EXISTS subscriptions (
                code TEXT PRIMARY KEY,
                telegram_id TEXT NOT NULL,
                device_id TEXT,
                expires TEXT NOT NULL,
                created_at TEXT NOT NULL
            )
        """)


@app.on_event("startup")
def startup():
    initialize_database()


class ActivationRequest(BaseModel):
    code: str = Field(min_length=1, max_length=50)
    device_id: str = Field(min_length=1, max_length=200)


class IssueRequest(BaseModel):
    telegram_id: str = Field(min_length=1, max_length=100)
    days: int = Field(default=30, ge=1, le=3650)


def new_code():
    alphabet = string.ascii_uppercase + string.digits
    return "-".join(
        "".join(secrets.choice(alphabet) for _ in range(4))
        for _ in range(3)
    )


def check_admin(x_admin_key: str):
    if not ADMIN_API_KEY or not compare_digest(
        x_admin_key, ADMIN_API_KEY
    ):
        raise HTTPException(
            status_code=403,
            detail="Admin access denied"
        )


@app.get("/")
def home():
    return {
        "service": "SAFA TV API",
        "status": "online"
    }


@app.get("/health")
def health():
    return {"status": "ok"}


@app.post("/admin/issue")
def issue_subscription(
    request: IssueRequest,
    x_admin_key: str = Header(default="")
):
    check_admin(x_admin_key)

    now = datetime.now(timezone.utc)
    expires = now + timedelta(days=request.days)

    with database() as conn:
        for _ in range(10):
            code = new_code()

            try:
                conn.execute(
                    """
                    INSERT INTO subscriptions
                    (code, telegram_id, device_id, expires, created_at)
                    VALUES (?, ?, NULL, ?, ?)
                    """,
                    (
                        code,
                        request.telegram_id,
                        expires.isoformat(),
                        now.isoformat(),
                    )
                )

                return {
                    "code": code,
                    "days": request.days,
                    "expires": expires.isoformat()
                }

            except sqlite3.IntegrityError:
                continue

    raise HTTPException(
        status_code=500,
        detail="Could not generate a unique subscription code"
    )


@app.post("/activate")
def activate(request: ActivationRequest):
    code = request.code.strip().upper()
    device_id = request.device_id.strip()

    if not device_id:
        raise HTTPException(400, "Invalid device ID")

    with database() as conn:
        conn.execute("BEGIN IMMEDIATE")

        item = conn.execute(
            "SELECT * FROM subscriptions WHERE code = ?",
            (code,)
        ).fetchone()

        if not item:
            raise HTTPException(404, "Invalid code")

        expires = datetime.fromisoformat(item["expires"])

        if datetime.now(timezone.utc) >= expires:
            conn.execute(
                "DELETE FROM subscriptions WHERE code = ?",
                (code,)
            )
            raise HTTPException(403, "Subscription expired")

        if item["device_id"] is None:
            conn.execute(
                """
                UPDATE subscriptions
                SET device_id = ?
                WHERE code = ?
                """,
                (device_id, code)
            )

        elif item["device_id"] != device_id:
            raise HTTPException(
                403,
                "Code belongs to another device"
            )

        return {
            "active": True,
            "expires": expires.isoformat()
        }
